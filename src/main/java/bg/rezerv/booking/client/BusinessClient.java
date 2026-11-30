package bg.rezerv.booking.client;

import bg.rezerv.booking.web.error.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class BusinessClient {

    private static final Logger log = LoggerFactory.getLogger(BusinessClient.class);

    private final RestClient restClient;

    public BusinessClient(RestClient businessRestClient) {
        this.restClient = businessRestClient;
    }

    public AvailabilityContext fetchAvailability(Long salonId, LocalDate from, LocalDate to) {
        try {
            AvailabilityContext ctx = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/internal/salons/{salonId}/availability-context")
                            .queryParam("from", from)
                            .queryParam("to", to)
                            .build(salonId))
                    .retrieve()
                    .body(AvailabilityContext.class);
            if (ctx == null) {
                throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                        "Няма данни от business");
            }
            return ctx;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "SALON_NOT_FOUND",
                        "Салонът не е намерен");
            }
            log.error("business availability failed salonId={}", salonId, ex);
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        } catch (RestClientException ex) {
            log.error("business availability failed salonId={}", salonId, ex);
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        }
    }

    public ScheduleScope fetchScheduleScope(Long userId) {
        try {
            ScheduleScope scope = restClient.get()
                    .uri("/internal/schedule/scope?userId={userId}", userId)
                    .retrieve()
                    .body(ScheduleScope.class);
            if (scope == null) {
                throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                        "Няма данни от business");
            }
            return new ScheduleScope(
                    scope.ownedSalons() == null ? List.of() : scope.ownedSalons(),
                    scope.staffMemberships() == null ? List.of() : scope.staffMemberships());
        } catch (RestClientResponseException ex) {
            log.error("business schedule scope failed userId={}", userId, ex);
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        } catch (RestClientException ex) {
            log.error("business schedule scope failed userId={}", userId, ex);
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        }
    }

    public ScheduleLabels fetchScheduleLabels(List<Long> salonIds, List<Long> serviceIds, List<Long> staffIds) {
        try {
            ScheduleLabels labels = restClient.post()
                    .uri("/internal/schedule/labels")
                    .body(new ScheduleLabelsRequest(salonIds, serviceIds, staffIds))
                    .retrieve()
                    .body(ScheduleLabels.class);
            if (labels == null) {
                return ScheduleLabels.empty();
            }
            return new ScheduleLabels(
                    labels.salons() == null ? List.of() : labels.salons(),
                    labels.services() == null ? List.of() : labels.services(),
                    labels.staff() == null ? List.of() : labels.staff());
        } catch (RestClientException ex) {
            log.error("business schedule labels failed", ex);
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        }
    }

    public boolean isColleague(Long salonId, Long userId) {
        try {
            ColleagueResponse response = restClient.get()
                    .uri("/internal/salons/{salonId}/colleagues/{userId}", salonId, userId)
                    .retrieve()
                    .body(ColleagueResponse.class);
            if (response == null) {
                throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                        "Няма данни от business");
            }
            log.info("Colleague salonId={} userId={} colleague={}", salonId, userId, response.colleague());
            return response.colleague();
        } catch (RestClientException ex) {
            log.error("business colleague check failed salonId={} userId={}", salonId, userId, ex);
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        }
    }

    public void addRating(Long salonId, int rating) {
        try {
            restClient.post()
                    .uri("/internal/salons/{salonId}/ratings", salonId)
                    .body(new SalonRatingRequest(rating))
                    .retrieve()
                    .toBodilessEntity();
            log.info("Salon rating sent salonId={} rating={}", salonId, rating);
        } catch (RestClientException ex) {
            log.error("business rating update failed salonId={}", salonId, ex);
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        }
    }

    public SalonActor fetchActor(Long salonId, Long userId) {
        try {
            SalonActor actor = restClient.get()
                    .uri("/internal/salons/{salonId}/actors/{userId}", salonId, userId)
                    .retrieve()
                    .body(SalonActor.class);
            if (actor == null) {
                throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                        "Няма данни от business");
            }
            return actor;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "SALON_NOT_FOUND",
                        "Салонът не е намерен");
            }
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        } catch (RestClientException ex) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "BUSINESS_UNAVAILABLE",
                    "Неуспешна връзка с business");
        }
    }

    public record AvailabilityContext(
            Long salonId,
            String timezone,
            List<DayHours> salonWorkingHours,
            List<ClosureDay> closures,
            List<StaffAvailability> staff,
            List<ServiceInfo> services) {
    }

    public record DayHours(int dayOfWeek, LocalTime openTime, LocalTime closeTime) {
    }

    public record ClosureDay(LocalDate closedOn, String reason) {
    }

    public record StaffAvailability(
            Long id,
            String displayName,
            List<Long> serviceIds,
            List<DayHours> workingHours,
            List<TimeOffInterval> timeOff) {
    }

    public record TimeOffInterval(Instant startsAt, Instant endsAt) {
    }

    public record ServiceInfo(Long id, String name, int durationMin, BigDecimal price, boolean active) {
    }

    public record SalonActor(Long salonId, Long userId, boolean owner, Long staffMemberId) {
    }

    public record ColleagueResponse(boolean colleague) {
    }

    private record SalonRatingRequest(int rating) {
    }

    public record ScheduleScope(List<SalonScope> ownedSalons, List<StaffScope> staffMemberships) {
    }

    public record SalonScope(Long id, String name, String cityName, String companyName) {
    }

    public record StaffScope(Long staffId, Long salonId, String salonName, String displayName) {
    }

    public record ScheduleLabels(List<SalonLabel> salons, List<NamedLabel> services, List<NamedLabel> staff) {
        public static ScheduleLabels empty() {
            return new ScheduleLabels(List.of(), List.of(), List.of());
        }
    }

    public record SalonLabel(Long id, String name, String cityName) {
    }

    public record NamedLabel(Long id, String name) {
    }

    private record ScheduleLabelsRequest(List<Long> salonIds, List<Long> serviceIds, List<Long> staffIds) {
    }
}
