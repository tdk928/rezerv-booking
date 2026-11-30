package bg.rezerv.booking.web.dto;

import bg.rezerv.booking.domain.AppointmentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.Builder;

public record ScheduleResponse(
        ScheduleView view,
        List<SalonScheduleResponse> salons,
        List<SalonScheduleResponse> visits) {

    /** График без отделен списък с посещения като клиент. */
    public ScheduleResponse(ScheduleView view, List<SalonScheduleResponse> salons) {
        this(view, salons, List.of());
    }

    public enum ScheduleView {
        CLIENT,
        STAFF,
        OWNER
    }

    public record SalonScheduleResponse(
            Long salonId,
            String salonName,
            String cityName,
            String companyName,
            List<ScheduleItemResponse> upcoming,
            List<ScheduleItemResponse> past) {
    }

    @Builder
    public record ScheduleItemResponse(
            Long id,
            Instant startsAt,
            Instant endsAt,
            AppointmentStatus status,
            BigDecimal priceSnapshot,
            String clientNote,
            Long serviceId,
            String serviceName,
            Long staffId,
            String staffName,
            Long clientUserId,
            String clientName,
            Integer myRating,
            boolean canRate) {
    }
}
