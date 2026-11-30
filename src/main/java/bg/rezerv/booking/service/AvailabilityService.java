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
import java.time.LocalTime;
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
        DateRange range = bookableRange(from, to, today);
        if (range == null) {
            log.info("No slots salonId={} serviceId={}: range is outside the horizon", salonId, serviceId);
            return List.of();
        }

        AvailabilityContext ctx = businessClient.fetchAvailability(salonId, range.from(), range.to());
        log.info("Availability context salonId={} hours={} closures={} staff={} services={}",
                salonId, ctx.salonWorkingHours().size(), ctx.closures().size(), ctx.staff().size(), ctx.services().size());
        ServiceInfo service = requireActiveService(ctx, serviceId);
        List<StaffAvailability> staffPool = staffFor(ctx, serviceId, staffId);
        if (staffPool.isEmpty()) {
            log.info("No slots salonId={} serviceId={}: no staff offers the service", salonId, serviceId);
            return List.of();
        }
        log.info("Slot search salonId={} serviceId={} from={} to={} staff={}",
                salonId, serviceId, range.from(), range.to(), staffPool.size());

        Map<Long, List<Appointment>> booked = bookedByStaff(staffPool, range);
        log.info("Booked appointments salonId={} staff={} withBookings={}",
                salonId, staffPool.size(), booked.size());
        List<DaySlotsResponse> days = slotsByDay(ctx, service, staffPool, booked, range, today);
        int slotCount = days.stream().mapToInt(day -> day.slots().size()).sum();
        log.info("Slots salonId={} serviceId={} days={} slots={}", salonId, serviceId, days.size(), slotCount);
        return days;
    }

    /** null, ако целият период е преди днес или след хоризонта. */
    private static DateRange bookableRange(LocalDate from, LocalDate to, LocalDate today) {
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
            return null;
        }
        return new DateRange(rangeFrom, rangeTo);
    }

    private static ServiceInfo requireActiveService(AvailabilityContext ctx, Long serviceId) {
        return ctx.services().stream()
                .filter(service -> service.id().equals(serviceId) && service.active())
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SERVICE_NOT_FOUND",
                        "Услугата не е намерена в обекта"));
    }

    /** Служители, които правят услугата. staffId стеснява до един, ако клиентът е избрал. */
    private static List<StaffAvailability> staffFor(AvailabilityContext ctx, Long serviceId, Long staffId) {
        return ctx.staff().stream()
                .filter(staff -> staff.serviceIds() != null && staff.serviceIds().contains(serviceId))
                .filter(staff -> staffId == null || staff.id().equals(staffId))
                .toList();
    }

    private Map<Long, List<Appointment>> bookedByStaff(List<StaffAvailability> staffPool, DateRange range) {
        Instant rangeStart = range.from().atStartOfDay(BookingHorizon.ZONE).toInstant();
        Instant rangeEnd = range.to().plusDays(1).atStartOfDay(BookingHorizon.ZONE).toInstant();
        List<Long> staffIds = staffPool.stream().map(StaffAvailability::id).toList();
        return appointmentRepository
                .findOverlapping(staffIds, AppointmentStatus.BOOKED, rangeStart, rangeEnd).stream()
                .collect(Collectors.groupingBy(Appointment::getStaffId));
    }

    private List<DaySlotsResponse> slotsByDay(AvailabilityContext ctx,
                                              ServiceInfo service,
                                              List<StaffAvailability> staffPool,
                                              Map<Long, List<Appointment>> booked,
                                              DateRange range,
                                              LocalDate today) {
        Set<LocalDate> closed = ctx.closures().stream()
                .map(closure -> closure.closedOn())
                .collect(Collectors.toCollection(HashSet::new));
        Map<Long, String> staffNames = staffPool.stream()
                .collect(Collectors.toMap(StaffAvailability::id, StaffAvailability::displayName));
        LocalDateTime now = LocalDateTime.now(BookingHorizon.ZONE);
        List<DaySlotsResponse> days = new ArrayList<>();
        for (LocalDate date = range.from(); !date.isAfter(range.to()); date = date.plusDays(1)) {
            DaySlotsResponse day = daySlots(ctx, service, staffPool, booked, staffNames, closed, date, today, now);
            if (day != null) {
                days.add(day);
            }
        }
        return days;
    }

    /** null, ако салонът е затворен, не работи този ден или никой няма свободен слот. */
    private DaySlotsResponse daySlots(AvailabilityContext ctx,
                                      ServiceInfo service,
                                      List<StaffAvailability> staffPool,
                                      Map<Long, List<Appointment>> booked,
                                      Map<Long, String> staffNames,
                                      Set<LocalDate> closed,
                                      LocalDate date,
                                      LocalDate today,
                                      LocalDateTime now) {
        if (closed.contains(date)) {
            return null;
        }
        SlotCalculator.DayHours salonDay = SlotCalculator.hoursForDay(toCalcList(ctx.salonWorkingHours()), date);
        if (salonDay == null) {
            return null;
        }
        Map<Long, List<LocalDateTime>> startsByStaff = new HashMap<>();
        for (StaffAvailability staff : staffPool) {
            List<LocalDateTime> starts = startsForStaff(staff, salonDay, booked, service.durationMin(), date, today, now);
            if (!starts.isEmpty()) {
                startsByStaff.put(staff.id(), starts);
            }
        }
        List<SlotCandidate> merged = SlotCalculator.mergeByStart(startsByStaff, service.durationMin());
        if (merged.isEmpty()) {
            return null;
        }
        return new DaySlotsResponse(date, merged.stream().map(slot -> toSlot(slot, staffNames)).toList());
    }

    /**
     * Смяната на служителя се реже до прозореца на салона.
     * За днес отпадат слотовете, които вече са минали.
     */
    private List<LocalDateTime> startsForStaff(StaffAvailability staff,
                                               SlotCalculator.DayHours salonDay,
                                               Map<Long, List<Appointment>> booked,
                                               int durationMin,
                                               LocalDate date,
                                               LocalDate today,
                                               LocalDateTime now) {
        SlotCalculator.DayHours staffDay = SlotCalculator.hoursForDay(toCalcList(staff.workingHours()), date);
        SlotCalculator.DayHours effective = staffDay != null ? staffDay : salonDay;
        LocalDateTime open = date.atTime(maxTime(effective.openTime(), salonDay.openTime()));
        LocalDateTime close = date.atTime(minTime(effective.closeTime(), salonDay.closeTime()));
        if (!close.isAfter(open)) {
            return List.of();
        }
        List<TimeRange> busy = new ArrayList<>();
        for (var off : staff.timeOff()) {
            busy.add(new TimeRange(
                    LocalDateTime.ofInstant(off.startsAt(), BookingHorizon.ZONE),
                    LocalDateTime.ofInstant(off.endsAt(), BookingHorizon.ZONE)));
        }
        for (Appointment appointment : booked.getOrDefault(staff.id(), List.of())) {
            busy.add(new TimeRange(
                    LocalDateTime.ofInstant(appointment.getStartsAt(), BookingHorizon.ZONE),
                    LocalDateTime.ofInstant(appointment.getEndsAt(), BookingHorizon.ZONE)));
        }
        List<TimeRange> free = SlotCalculator.subtractBusy(new TimeRange(open, close), busy);
        return SlotCalculator.startsInFreeWindows(free, durationMin, date.equals(today) ? now : null);
    }

    private static SlotResponse toSlot(SlotCandidate slot, Map<Long, String> staffNames) {
        return new SlotResponse(
                slot.startsAt().atZone(BookingHorizon.ZONE).toInstant(),
                slot.endsAt().atZone(BookingHorizon.ZONE).toInstant(),
                slot.staffIds(),
                slot.staffIds().stream()
                        .map(id -> new StaffOptionResponse(id, staffNames.get(id)))
                        .toList());
    }

    private static List<SlotCalculator.DayHours> toCalcList(List<BusinessClient.DayHours> hours) {
        if (hours == null) {
            return List.of();
        }
        return hours.stream()
                .map(hoursRow -> new SlotCalculator.DayHours(hoursRow.dayOfWeek(), hoursRow.openTime(), hoursRow.closeTime()))
                .toList();
    }

    private static LocalTime maxTime(LocalTime a, LocalTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalTime minTime(LocalTime a, LocalTime b) {
        return a.isBefore(b) ? a : b;
    }

    private record DateRange(LocalDate from, LocalDate to) {
    }
}
