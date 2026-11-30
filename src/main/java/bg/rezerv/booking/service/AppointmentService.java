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
import bg.rezerv.booking.web.dto.SlotResponse;
import bg.rezerv.booking.web.error.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Запазване и смяна на статус. Слотът се проверява два пъти: преди и след Redis lock-а. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppointmentService {

    private final AvailabilityService availabilityService;
    private final BusinessClient businessClient;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentStatusHistoryRepository historyRepository;
    private final SlotLockService slotLockService;

    /** Клиент запазва един свободен слот при избран служител. */
    @Transactional
    public AppointmentResponse create(RequestContext ctx, CreateAppointmentRequest request) {
        RequestContext.requireClientRole(ctx);
        log.info("Booking started userId={} salonId={} serviceId={} staffId={} startsAt={}",
                ctx.userId(), request.salonId(), request.serviceId(), request.staffId(), request.startsAt());
        requireStaff(request);
        log.info("Booking staff accepted staffId={}", request.staffId());
        LocalDate date = requireBookableStart(request.startsAt());
        log.info("Booking date accepted date={}", date);
        requireOfferedSlot(request, date);
        log.info("Booking offered slot startsAt={}", request.startsAt());
        ServiceInfo service = requireActiveService(request, date);
        log.info("Booking service id={} durationMin={}", service.id(), service.durationMin());
        return saveUnderLock(ctx, request, date, service);
    }

    private static void requireStaff(CreateAppointmentRequest request) {
        if (request.staffId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "STAFF_REQUIRED",
                    "Изберете точно един служител");
        }
    }

    /** Датата трябва да е до месец напред и часът да не е минал. */
    private static LocalDate requireBookableStart(Instant startsAt) {
        LocalDate date = LocalDate.ofInstant(startsAt, BookingHorizon.ZONE);
        if (!BookingHorizon.isDateBookable(date, LocalDate.now(BookingHorizon.ZONE))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DATE_OUT_OF_HORIZON",
                    "Можете да запазвате само до 1 месец напред");
        }
        if (!startsAt.isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SLOT_IN_PAST", "Часът е в миналото");
        }
        return date;
    }

    private void requireOfferedSlot(CreateAppointmentRequest request, LocalDate date) {
        SlotResponse slot = availabilityService.listSlots(
                        request.salonId(), request.serviceId(), date, date, request.staffId()).stream()
                .flatMap(day -> day.slots().stream())
                .filter(candidate -> candidate.startsAt().equals(request.startsAt()))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "SLOT_UNAVAILABLE",
                        "Часът вече не е свободен"));
        if (!slot.staffIds().contains(request.staffId())) {
            throw new ApiException(HttpStatus.CONFLICT, "STAFF_UNAVAILABLE",
                    "Избраният служител не е свободен за този час");
        }
    }

    private ServiceInfo requireActiveService(CreateAppointmentRequest request, LocalDate date) {
        AvailabilityContext context = businessClient.fetchAvailability(request.salonId(), date, date);
        return context.services().stream()
                .filter(service -> service.id().equals(request.serviceId()) && service.active())
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SERVICE_NOT_FOUND",
                        "Услугата не е намерена"));
    }

    /**
     * Lock-ът спира втория клиент за същия слот.
     * След него слотът се проверява пак, защото първата проверка е била преди lock-а.
     */
    private AppointmentResponse saveUnderLock(RequestContext ctx,
                                              CreateAppointmentRequest request,
                                              LocalDate date,
                                              ServiceInfo service) {
        Long staffId = request.staffId();
        try (AutoCloseable ignored = slotLockService.lock(staffId, request.startsAt())) {
            log.info("Booking lock held staffId={} startsAt={}", staffId, request.startsAt());
            boolean stillFree = availabilityService.listSlots(
                            request.salonId(), request.serviceId(), date, date, staffId).stream()
                    .flatMap(day -> day.slots().stream())
                    .anyMatch(slot -> slot.startsAt().equals(request.startsAt())
                            && slot.staffIds().contains(staffId));
            log.info("Booking rechecked slot staffId={} stillFree={}", staffId, stillFree);
            if (!stillFree) {
                throw new ApiException(HttpStatus.CONFLICT, "SLOT_UNAVAILABLE",
                        "Часът вече не е свободен");
            }
            log.info("Booking slot still free staffId={} startsAt={}", staffId, request.startsAt());
            return saveBooked(ctx, request, service, staffId);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Booking failed salonId={} staffId={}", request.salonId(), staffId, ex);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Вътрешна грешка");
        }
    }

    private AppointmentResponse saveBooked(RequestContext ctx,
                                           CreateAppointmentRequest request,
                                           ServiceInfo service,
                                           Long staffId) {
        Instant endsAt = request.startsAt().plusSeconds(service.durationMin() * 60L);
        Appointment appointment = appointmentRepository.save(Appointment.builder()
                .salonId(request.salonId())
                .staffId(staffId)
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
        log.info("Booked appointment id={} salonId={} staffId={} clientUserId={}",
                appointment.getId(), request.salonId(), staffId, ctx.userId());
        return AppointmentResponse.from(appointment);
    }

    /** Резервациите на текущия клиент, най-новите първи. */
    @Transactional(readOnly = true)
    public List<AppointmentResponse> myAppointments(RequestContext ctx) {
        RequestContext.requireClientRole(ctx);
        List<AppointmentResponse> appointments = appointmentRepository
                .findByClientUserIdOrderByStartsAtDesc(ctx.userId()).stream()
                .map(AppointmentResponse::from)
                .toList();
        log.info("Listed {} appointments for client userId={}", appointments.size(), ctx.userId());
        return appointments;
    }

    /** Собственик или служител маркира часа като приключен. */
    @Transactional
    public AppointmentResponse complete(RequestContext ctx, Long appointmentId) {
        return transitionBySalonActor(ctx, appointmentId, AppointmentStatus.COMPLETED);
    }

    /** Собственик или служител маркира, че клиентът не е дошъл. */
    @Transactional
    public AppointmentResponse noShow(RequestContext ctx, Long appointmentId) {
        return transitionBySalonActor(ctx, appointmentId, AppointmentStatus.NO_SHOW);
    }

    /** Клиентът, собственикът или служител на обекта може да откаже часа. */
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
        log.info("Appointment id={} {} -> {} by userId={}", appointment.getId(), old, to, changedBy);
        return AppointmentResponse.from(appointment);
    }
}
