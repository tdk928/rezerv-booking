package bg.rezerv.booking.service;

import bg.rezerv.booking.client.BusinessClient;
import bg.rezerv.booking.client.BusinessClient.AvailabilityContext;
import bg.rezerv.booking.client.BusinessClient.ServiceInfo;
import bg.rezerv.booking.client.BusinessClient.StaffAvailability;
import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.domain.AppointmentStatus;
import bg.rezerv.booking.repository.AppointmentRepository;
import bg.rezerv.booking.service.SlotCalculator.SlotCandidate;
import bg.rezerv.booking.service.SlotCalculator.TimeRange;
import bg.rezerv.booking.web.dto.DaySlotsResponse;
import bg.rezerv.booking.web.dto.SlotResponse;
import bg.rezerv.booking.web.dto.StaffOptionResponse;
import bg.rezerv.booking.web.error.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Свободни слотове за публичната страница на салона. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AvailabilityService {

    private final BusinessClient businessClient;
    private final AppointmentRepository appointmentRepository;

    /** Слотове в хоризонта за резервация. Минали дни и дни след месец се отрязват. */
    @Transactional(readOnly = true)
    public List<DaySlotsResponse> listSlots(Long salonId, Long serviceId, LocalDate from, LocalDate to, Long staffId) {
        LocalDate today = LocalDate.now(BookingHorizon.ZONE);
        LocalDate horizonEnd = BookingHorizon.latestBookableDate(today);
        LocalDate rangeFrom = from != null ? from : today;
        LocalDate rangeTo = to != null ? to : horizonEnd;
        if (rangeFrom.isBefore(today)) {
            rangeFrom = today;
        }
        if (rangeTo.isAfter(horizonEnd)) {
            rangeTo = horizonEnd;
        }
        if (rangeTo.isBefore(rangeFrom)) {
            log.info("No slots salonId={} serviceId={}: range is outside the horizon", salonId, serviceId);
            return List.of();
        }

        AvailabilityContext ctx = businessClient.fetchAvailability(salonId, rangeFrom, rangeTo);
        ServiceInfo service = ctx.services().stream()
                .filter(s -> s.id().equals(serviceId) && s.active())
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SERVICE_NOT_FOUND",
                        "Услугата не е намерена в обекта"));

        Set<LocalDate> closed = ctx.closures().stream()
                .map(c -> c.closedOn())
                .collect(Collectors.toCollection(HashSet::new));

        List<StaffAvailability> staffPool = ctx.staff().stream()
                .filter(s -> s.serviceIds() != null && s.serviceIds().contains(serviceId))
                .filter(s -> staffId == null || s.id().equals(staffId))
                .toList();
        if (staffPool.isEmpty()) {
            log.info("No slots salonId={} serviceId={}: no staff offers the service", salonId, serviceId);
            return List.of();
        }

        Instant rangeStart = rangeFrom.atStartOfDay(BookingHorizon.ZONE).toInstant();
        Instant rangeEnd = rangeTo.plusDays(1).atStartOfDay(BookingHorizon.ZONE).toInstant();
        List<Long> staffIds = staffPool.stream().map(StaffAvailability::id).toList();
        Map<Long, String> staffNames = staffPool.stream()
                .collect(Collectors.toMap(StaffAvailability::id, StaffAvailability::displayName));
        Map<Long, List<Appointment>> apptsByStaff = appointmentRepository
                .findOverlapping(staffIds, AppointmentStatus.BOOKED, rangeStart, rangeEnd).stream()
                .collect(Collectors.groupingBy(Appointment::getStaffId));

        LocalDateTime now = LocalDateTime.now(BookingHorizon.ZONE);
        List<DaySlotsResponse> days = new ArrayList<>();

        for (LocalDate date = rangeFrom; !date.isAfter(rangeTo); date = date.plusDays(1)) {
            if (closed.contains(date)) {
                continue;
            }
            SlotCalculator.DayHours salonDay =
                    SlotCalculator.hoursForDay(toCalcList(ctx.salonWorkingHours()), date);
            if (salonDay == null) {
                continue;
            }

            Map<Long, List<LocalDateTime>> startsByStaff = new HashMap<>();
            for (StaffAvailability staff : staffPool) {
                SlotCalculator.DayHours staffDay =
                        SlotCalculator.hoursForDay(toCalcList(staff.workingHours()), date);
                SlotCalculator.DayHours effective = staffDay != null ? staffDay : salonDay;
                // Clamp to salon window
                LocalDateTime open = date.atTime(maxTime(effective.openTime(), salonDay.openTime()));
                LocalDateTime close = date.atTime(minTime(effective.closeTime(), salonDay.closeTime()));
                if (!close.isAfter(open)) {
                    continue;
                }
                TimeRange work = new TimeRange(open, close);
                List<TimeRange> busy = new ArrayList<>();
                for (var off : staff.timeOff()) {
                    busy.add(new TimeRange(
                            LocalDateTime.ofInstant(off.startsAt(), BookingHorizon.ZONE),
                            LocalDateTime.ofInstant(off.endsAt(), BookingHorizon.ZONE)));
                }
                for (Appointment a : apptsByStaff.getOrDefault(staff.id(), List.of())) {
                    busy.add(new TimeRange(
                            LocalDateTime.ofInstant(a.getStartsAt(), BookingHorizon.ZONE),
                            LocalDateTime.ofInstant(a.getEndsAt(), BookingHorizon.ZONE)));
                }
                List<TimeRange> free = SlotCalculator.subtractBusy(work, busy);
                List<LocalDateTime> starts = SlotCalculator.startsInFreeWindows(
                        free, service.durationMin(), date.equals(today) ? now : null);
                if (!starts.isEmpty()) {
                    startsByStaff.put(staff.id(), starts);
                }
            }
            List<SlotCandidate> merged = SlotCalculator.mergeByStart(startsByStaff, service.durationMin());
            if (!merged.isEmpty()) {
                days.add(new DaySlotsResponse(
                        date,
                        merged.stream()
                                .map(s -> new SlotResponse(
                                        s.startsAt().atZone(BookingHorizon.ZONE).toInstant(),
                                        s.endsAt().atZone(BookingHorizon.ZONE).toInstant(),
                                        s.staffIds(),
                                        s.staffIds().stream()
                                                .map(id -> new StaffOptionResponse(id, staffNames.get(id)))
                                                .toList()))
                                .toList()));
            }
        }
        int slotCount = days.stream().mapToInt(day -> day.slots().size()).sum();
        log.info("Slots salonId={} serviceId={} days={} slots={}", salonId, serviceId, days.size(), slotCount);
        return days;
    }

    private static List<SlotCalculator.DayHours> toCalcList(
            List<bg.rezerv.booking.client.BusinessClient.DayHours> hours) {
        if (hours == null) {
            return List.of();
        }
        return hours.stream()
                .map(h -> new SlotCalculator.DayHours(h.dayOfWeek(), h.openTime(), h.closeTime()))
                .toList();
    }

    private static java.time.LocalTime maxTime(java.time.LocalTime a, java.time.LocalTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static java.time.LocalTime minTime(java.time.LocalTime a, java.time.LocalTime b) {
        return a.isBefore(b) ? a : b;
    }
}
