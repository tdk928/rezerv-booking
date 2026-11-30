package bg.rezerv.booking.service;

import bg.rezerv.booking.client.BusinessClient;
import bg.rezerv.booking.client.BusinessClient.NamedLabel;
import bg.rezerv.booking.client.BusinessClient.SalonLabel;
import bg.rezerv.booking.client.BusinessClient.SalonScope;
import bg.rezerv.booking.client.BusinessClient.ScheduleLabels;
import bg.rezerv.booking.client.BusinessClient.ScheduleScope;
import bg.rezerv.booking.client.BusinessClient.StaffScope;
import bg.rezerv.booking.client.CasClient;
import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.domain.AppointmentStatus;
import bg.rezerv.booking.domain.Review;
import bg.rezerv.booking.repository.AppointmentRepository;
import bg.rezerv.booking.repository.ReviewRepository;
import bg.rezerv.booking.web.RequestContext;
import bg.rezerv.booking.web.dto.ScheduleResponse;
import bg.rezerv.booking.web.dto.ScheduleResponse.SalonScheduleResponse;
import bg.rezerv.booking.web.dto.ScheduleResponse.ScheduleItemResponse;
import bg.rezerv.booking.web.dto.ScheduleResponse.ScheduleView;
import bg.rezerv.booking.web.error.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * График според ролята: клиент вижда само своите резервации, служител — само
 * часовете на които е назначен, собственик — всички часове в неговите обекти.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduleService {

    private static final String ROLE_OWNER = "BUSINESS_OWNER";
    private static final String ROLE_STAFF = "STAFF";
    private static final String ROLE_CLIENT = "CLIENT";

    private final BusinessClient businessClient;
    private final CasClient casClient;
    private final AppointmentRepository appointmentRepository;
    private final ReviewRepository reviewRepository;

    /** График според първата подходяща роля: собственик, после служител, после клиент. */
    @Transactional(readOnly = true)
    public ScheduleResponse schedule(RequestContext ctx) {
        RequestContext.requireAuthenticated(ctx);
        log.info("Schedule userId={}", ctx.userId());
        ScheduleScope scope = businessClient.fetchScheduleScope(ctx.userId());
        log.info("Schedule scope userId={} owned={} staff={}",
                ctx.userId(), scope.ownedSalons().size(), scope.staffMemberships().size());
        Instant now = Instant.now();
        if (ctx.hasRole(ROLE_OWNER) && !scope.ownedSalons().isEmpty()) {
            ScheduleResponse response = withVisits(ownerSchedule(scope, ctx.userId(), now), ctx.userId(), now);
            log.info("Owner schedule userId={} salons={} visits={}",
                    ctx.userId(), response.salons().size(), response.visits().size());
            return response;
        }
        if (ctx.hasRole(ROLE_STAFF) && !scope.staffMemberships().isEmpty()) {
            ScheduleResponse response = withVisits(staffSchedule(scope, ctx.userId(), now), ctx.userId(), now);
            log.info("Staff schedule userId={} salons={} visits={}",
                    ctx.userId(), response.salons().size(), response.visits().size());
            return response;
        }
        if (ctx.hasRole(ROLE_CLIENT)) {
            ScheduleResponse response = clientSchedule(ctx.userId(), now);
            log.info("Client schedule userId={} salons={}", ctx.userId(), response.salons().size());
            return response;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Нямате достъп до часове");
    }

    private ScheduleResponse ownerSchedule(ScheduleScope scope, Long userId, Instant now) {
        List<Long> salonIds = scope.ownedSalons().stream().map(SalonScope::id).toList();
        List<Appointment> appointments = appointmentRepository.findBySalonIdInOrderByStartsAtAsc(salonIds);
        log.info("Owner appointments salons={} count={}", salonIds.size(), appointments.size());
        Catalog catalog = loadCatalog(appointments);
        RateHints hints = rateHints(userId, appointments);
        Map<Long, List<Appointment>> bySalon = groupBySalon(appointments);
        List<SalonScheduleResponse> salons = new ArrayList<>();
        for (SalonScope salon : scope.ownedSalons()) {
            salons.add(toSalon(
                    salon.id(),
                    salon.name(),
                    salon.cityName(),
                    salon.companyName(),
                    bySalon.getOrDefault(salon.id(), List.of()),
                    catalog,
                    now,
                    hints));
        }
        return new ScheduleResponse(ScheduleView.OWNER, salons);
    }

    private ScheduleResponse staffSchedule(ScheduleScope scope, Long userId, Instant now) {
        List<Long> staffIds = scope.staffMemberships().stream().map(StaffScope::staffId).distinct().toList();
        List<Appointment> appointments = appointmentRepository.findByStaffIdInOrderByStartsAtAsc(staffIds);
        log.info("Staff appointments staff={} count={}", staffIds.size(), appointments.size());
        Catalog catalog = loadCatalog(appointments);
        RateHints hints = rateHints(userId, appointments);
        Map<Long, List<Appointment>> bySalon = groupBySalon(appointments);
        Map<Long, StaffScope> salonOrder = new LinkedHashMap<>();
        for (StaffScope membership : scope.staffMemberships()) {
            salonOrder.putIfAbsent(membership.salonId(), membership);
        }
        List<SalonScheduleResponse> salons = new ArrayList<>();
        for (StaffScope membership : salonOrder.values()) {
            salons.add(toSalon(
                    membership.salonId(),
                    membership.salonName(),
                    null,
                    null,
                    bySalon.getOrDefault(membership.salonId(), List.of()),
                    catalog,
                    now,
                    hints));
        }
        return new ScheduleResponse(ScheduleView.STAFF, salons);
    }

    private ScheduleResponse clientSchedule(Long userId, Instant now) {
        return new ScheduleResponse(ScheduleView.CLIENT, clientSalons(userId, now));
    }

    /** Посещенията на човека като клиент, дори когато основният график е на служител. */
    private List<SalonScheduleResponse> clientSalons(Long userId, Instant now) {
        List<Appointment> appointments = appointmentRepository.findByClientUserIdOrderByStartsAtDesc(userId);
        log.info("Client appointments userId={} count={}", userId, appointments.size());
        if (appointments.isEmpty()) {
            return List.of();
        }
        Catalog catalog = loadCatalog(appointments);
        RateHints hints = rateHints(userId, appointments);
        Map<Long, List<Appointment>> bySalon = groupBySalon(appointments);
        List<Long> salonIds = new ArrayList<>(bySalon.keySet());
        salonIds.sort(Comparator.comparing(id -> salonName(id, catalog), String.CASE_INSENSITIVE_ORDER));
        List<SalonScheduleResponse> salons = new ArrayList<>();
        for (Long salonId : salonIds) {
            SalonLabel label = catalog.salons().get(salonId);
            salons.add(toSalon(
                    salonId,
                    label == null || label.name() == null ? "Обект" : label.name(),
                    label == null ? "" : label.cityName(),
                    null,
                    bySalon.get(salonId),
                    catalog,
                    now,
                    hints));
        }
        return salons;
    }

    private ScheduleResponse withVisits(ScheduleResponse work, Long userId, Instant now) {
        return new ScheduleResponse(work.view(), work.salons(), clientSalons(userId, now));
    }

    /** Имената идват от business и CAS едновременно. Двете викания не зависят едно от друго. */
    private Catalog loadCatalog(List<Appointment> appointments) {
        if (appointments.isEmpty()) {
            log.info("Schedule catalog skipped: no appointments");
            return Catalog.empty();
        }
        List<Long> salonIds = appointments.stream().map(Appointment::getSalonId).distinct().toList();
        List<Long> serviceIds = appointments.stream().map(Appointment::getServiceId).distinct().toList();
        List<Long> staffIds = appointments.stream().map(Appointment::getStaffId).distinct().toList();
        List<Long> clientIds = appointments.stream()
                .map(Appointment::getClientUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        log.info("Schedule catalog ids salons={} services={} staff={} clients={}",
                salonIds.size(), serviceIds.size(), staffIds.size(), clientIds.size());
        ScheduleLabels labels;
        List<CasClient.UserSummary> users;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<ScheduleLabels> labelsFuture = executor.submit(
                    () -> businessClient.fetchScheduleLabels(salonIds, serviceIds, staffIds));
            Future<List<CasClient.UserSummary>> usersFuture = executor.submit(() -> casClient.lookupUsers(clientIds));
            log.info("Schedule catalog waiting for business labels");
            labels = await(labelsFuture);
            log.info("Schedule catalog labels salons={} services={} staff={}",
                    labels.salons().size(), labels.services().size(), labels.staff().size());
            log.info("Schedule catalog waiting for CAS clients");
            users = await(usersFuture);
            log.info("Schedule catalog clients={}", users.size());
        }
        return catalogFrom(labels, users);
    }

    /** Празно име на клиент не влиза в картата и графикът остава с „Клиент“. */
    private static Catalog catalogFrom(ScheduleLabels labels, List<CasClient.UserSummary> users) {
        Map<Long, SalonLabel> salons = new HashMap<>();
        for (SalonLabel salon : labels.salons()) {
            if (salon.id() != null) {
                salons.put(salon.id(), salon);
            }
        }
        Map<Long, String> services = namesById(labels.services());
        Map<Long, String> staff = namesById(labels.staff());
        Map<Long, String> clients = new HashMap<>();
        for (CasClient.UserSummary user : users) {
            if (user.id() == null) {
                continue;
            }
            String name = ((user.firstName() == null ? "" : user.firstName()) + " "
                    + (user.lastName() == null ? "" : user.lastName())).trim();
            if (!name.isEmpty()) {
                clients.put(user.id(), name);
            }
        }
        return new Catalog(salons, services, staff, clients);
    }

    private static Map<Long, String> namesById(List<NamedLabel> labels) {
        Map<Long, String> names = new HashMap<>();
        for (NamedLabel label : labels) {
            if (label.id() != null && label.name() != null) {
                names.put(label.id(), label.name());
            }
        }
        return names;
    }

    private static <T> T await(Future<T> future) {
        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Вътрешна грешка");
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Вътрешна грешка");
        }
    }

    private SalonScheduleResponse toSalon(Long salonId,
                                          String salonName,
                                          String cityName,
                                          String companyName,
                                          List<Appointment> appointments,
                                          Catalog catalog,
                                          Instant now,
                                          RateHints hints) {
        List<ScheduleItemResponse> upcoming = new ArrayList<>();
        List<ScheduleItemResponse> past = new ArrayList<>();
        for (Appointment appointment : appointments) {
            ScheduleItemResponse item = toItem(appointment, catalog, hints);
            if (appointment.getEndsAt() != null && appointment.getEndsAt().isAfter(now)) {
                upcoming.add(item);
            } else {
                past.add(item);
            }
        }
        upcoming.sort(Comparator.comparing(ScheduleItemResponse::startsAt));
        past.sort(Comparator.comparing(ScheduleItemResponse::startsAt).reversed());
        return new SalonScheduleResponse(salonId, salonName, cityName, companyName, upcoming, past);
    }

    private ScheduleItemResponse toItem(Appointment appointment, Catalog catalog, RateHints hints) {
        Integer myRating = hints.ratings().get(appointment.getId());
        boolean ownVisit = hints.viewerId().equals(appointment.getClientUserId());
        boolean canRate = ownVisit
                && appointment.getStatus() == AppointmentStatus.COMPLETED
                && myRating == null
                && !colleague(appointment.getSalonId(), hints);
        return ScheduleItemResponse.builder()
                .id(appointment.getId())
                .startsAt(appointment.getStartsAt())
                .endsAt(appointment.getEndsAt())
                .status(appointment.getStatus())
                .priceSnapshot(appointment.getPriceSnapshot())
                .clientNote(appointment.getClientNote())
                .serviceId(appointment.getServiceId())
                .serviceName(catalog.services().getOrDefault(appointment.getServiceId(), "Услуга"))
                .staffId(appointment.getStaffId())
                .staffName(catalog.staff().getOrDefault(appointment.getStaffId(), "Служител"))
                .clientUserId(appointment.getClientUserId())
                .clientName(catalog.clients().getOrDefault(appointment.getClientUserId(), "Клиент"))
                .myRating(myRating)
                .canRate(canRate)
                .build();
    }

    private RateHints rateHints(Long viewerId, List<Appointment> appointments) {
        return new RateHints(viewerId, ratingsOf(appointments), new HashMap<>());
    }

    private Map<Long, Integer> ratingsOf(List<Appointment> appointments) {
        List<Long> ids = appointments.stream().map(Appointment::getId).filter(Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        log.info("Schedule reviews requested={}", ids.size());
        Map<Long, Integer> ratings = new HashMap<>();
        for (Review review : reviewRepository.findByAppointmentIdIn(ids)) {
            ratings.put(review.getAppointmentId(), (int) review.getRating());
        }
        log.info("Schedule reviews loaded={}", ratings.size());
        return ratings;
    }

    /** Колега се пита само за приключен собствен час без оценка, и се пази за салона. */
    private boolean colleague(Long salonId, RateHints hints) {
        return hints.colleagues().computeIfAbsent(salonId,
                id -> businessClient.isColleague(id, hints.viewerId()));
    }

    private static Map<Long, List<Appointment>> groupBySalon(List<Appointment> appointments) {
        Map<Long, List<Appointment>> bySalon = new LinkedHashMap<>();
        for (Appointment appointment : appointments) {
            bySalon.computeIfAbsent(appointment.getSalonId(), id -> new ArrayList<>()).add(appointment);
        }
        return bySalon;
    }

    private static String salonName(Long salonId, Catalog catalog) {
        SalonLabel label = catalog.salons().get(salonId);
        if (label == null || label.name() == null || label.name().isBlank()) {
            return "Обект";
        }
        return label.name();
    }

    private record RateHints(Long viewerId, Map<Long, Integer> ratings, Map<Long, Boolean> colleagues) {
    }

    private record Catalog(
            Map<Long, SalonLabel> salons,
            Map<Long, String> services,
            Map<Long, String> staff,
            Map<Long, String> clients) {

        static Catalog empty() {
            return new Catalog(Map.of(), Map.of(), Map.of(), Map.of());
        }
    }
}
