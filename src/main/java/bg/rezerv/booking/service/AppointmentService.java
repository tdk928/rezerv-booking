package bg.rezerv.booking.service;

import bg.rezerv.booking.client.BusinessClient;
import bg.rezerv.booking.client.BusinessClient.AvailabilityContext;
import bg.rezerv.booking.client.BusinessClient.SalonActor;
import bg.rezerv.booking.client.BusinessClient.ServiceInfo;
import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.domain.AppointmentStatus;
import bg.rezerv.booking.domain.AppointmentStatusHistory;
import bg.rezerv.booking.repository.AppointmentRepository;
import bg.rezerv.booking.repository.AppointmentStatusHistoryRepository;
import bg.rezerv.booking.web.RequestContext;
import bg.rezerv.booking.web.dto.AppointmentResponse;
import bg.rezerv.booking.web.dto.CreateAppointmentRequest;
import bg.rezerv.booking.web.dto.DaySlotsResponse;
import bg.rezerv.booking.web.dto.SlotResponse;
import bg.rezerv.booking.web.error.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService {

    private final AvailabilityService availabilityService;
    private final BusinessClient businessClient;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentStatusHistoryRepository historyRepository;
    private final SlotLockService slotLockService;

    public AppointmentService(AvailabilityService availabilityService,
                              BusinessClient businessClient,
                              AppointmentRepository appointmentRepository,
                              AppointmentStatusHistoryRepository historyRepository,
                              SlotLockService slotLockService) {
        this.availabilityService = availabilityService;
        this.businessClient = businessClient;
        this.appointmentRepository = appointmentRepository;
        this.historyRepository = historyRepository;
        this.slotLockService = slotLockService;
    }

    @Transactional
    public AppointmentResponse create(RequestContext ctx, CreateAppointmentRequest request) {
        RequestContext.requireClientRole(ctx);
        LocalDate date = LocalDate.ofInstant(request.startsAt(), BookingHorizon.ZONE);
        if (!BookingHorizon.isDateBookable(date, LocalDate.now(BookingHorizon.ZONE))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DATE_OUT_OF_HORIZON",
                    "Можете да запазвате само до 1 месец напред");
        }
        if (!request.startsAt().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SLOT_IN_PAST", "Часът е в миналото");
        }

        List<DaySlotsResponse> days = availabilityService.listSlots(
                request.salonId(), request.serviceId(), date, date, request.staffId());
        SlotResponse slot = days.stream()
                .flatMap(d -> d.slots().stream())
                .filter(s -> s.startsAt().equals(request.startsAt()))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "SLOT_UNAVAILABLE",
                        "Часът вече не е свободен"));

        final Long assignedStaffId;
        if (request.staffId() == null) {
            List<Long> candidates = slot.staffIds();
            assignedStaffId = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        } else if (!slot.staffIds().contains(request.staffId())) {
            throw new ApiException(HttpStatus.CONFLICT, "STAFF_UNAVAILABLE",
                    "Избраният служител не е свободен за този час");
        } else {
            assignedStaffId = request.staffId();
        }

        AvailabilityContext biz = businessClient.fetchAvailability(request.salonId(), date, date);
        ServiceInfo service = biz.services().stream()
                .filter(s -> s.id().equals(request.serviceId()) && s.active())
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SERVICE_NOT_FOUND",
                        "Услугата не е намерена"));

        Instant endsAt = request.startsAt().plusSeconds(service.durationMin() * 60L);

        try (AutoCloseable ignored = slotLockService.lock(assignedStaffId, request.startsAt())) {
            // re-check after lock
            boolean stillFree = availabilityService.listSlots(
                            request.salonId(), request.serviceId(), date, date, assignedStaffId).stream()
                    .flatMap(d -> d.slots().stream())
                    .anyMatch(s -> s.startsAt().equals(request.startsAt())
                            && s.staffIds().contains(assignedStaffId));
            if (!stillFree) {
                throw new ApiException(HttpStatus.CONFLICT, "SLOT_UNAVAILABLE",
                        "Часът вече не е свободен");
            }

            Appointment appointment = appointmentRepository.save(Appointment.builder()
                    .salonId(request.salonId())
                    .staffId(assignedStaffId)
                    .serviceId(request.serviceId())
                    .clientUserId(ctx.userId())
                    .startsAt(request.startsAt())
                    .endsAt(endsAt)
                    .status(AppointmentStatus.BOOKED)
                    .priceSnapshot(service.price())
                    .clientNote(request.clientNote())
                    .createdAt(Instant.now())
                    .build());
            historyRepository.save(AppointmentStatusHistory.builder()
                    .appointmentId(appointment.getId())
                    .oldStatus(null)
                    .newStatus(AppointmentStatus.BOOKED)
                    .changedBy(ctx.userId())
                    .changedAt(Instant.now())
                    .build());
            return AppointmentResponse.from(appointment);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Вътрешна грешка");
        }
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> myAppointments(RequestContext ctx) {
        RequestContext.requireClientRole(ctx);
        return appointmentRepository.findByClientUserIdOrderByStartsAtDesc(ctx.userId()).stream()
                .map(AppointmentResponse::from)
                .toList();
    }

    @Transactional
    public AppointmentResponse complete(RequestContext ctx, Long appointmentId) {
        return transitionBySalonActor(ctx, appointmentId, AppointmentStatus.COMPLETED);
    }

    @Transactional
    public AppointmentResponse noShow(RequestContext ctx, Long appointmentId) {
        return transitionBySalonActor(ctx, appointmentId, AppointmentStatus.NO_SHOW);
    }

    @Transactional
    public AppointmentResponse cancel(RequestContext ctx, Long appointmentId) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND",
                        "Резервацията не е намерена"));
        boolean client = appointment.getClientUserId().equals(ctx.userId());
        SalonActor actor = businessClient.fetchActor(appointment.getSalonId(), ctx.userId());
        if (!client && !actor.owner() && actor.staffMemberId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Нямате права");
        }
        return applyTransition(appointment, AppointmentStatus.CANCELLED, ctx.userId());
    }

    private AppointmentResponse transitionBySalonActor(RequestContext ctx,
                                                       Long appointmentId,
                                                       AppointmentStatus to) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND",
                        "Резервацията не е намерена"));
        SalonActor actor = businessClient.fetchActor(appointment.getSalonId(), ctx.userId());
        if (!actor.owner() && actor.staffMemberId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Само собственик или служител на обекта може да смени статуса");
        }
        return applyTransition(appointment, to, ctx.userId());
    }

    private AppointmentResponse applyTransition(Appointment appointment, AppointmentStatus to, Long changedBy) {
        if (!AppointmentStatusTransitions.canTransition(appointment.getStatus(), to)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Невалиден преход от " + appointment.getStatus() + " към " + to);
        }
        AppointmentStatus old = appointment.getStatus();
        appointment.setStatus(to);
        appointmentRepository.save(appointment);
        historyRepository.save(AppointmentStatusHistory.builder()
                .appointmentId(appointment.getId())
                .oldStatus(old)
                .newStatus(to)
                .changedBy(changedBy)
                .changedAt(Instant.now())
                .build());
        return AppointmentResponse.from(appointment);
    }
}
