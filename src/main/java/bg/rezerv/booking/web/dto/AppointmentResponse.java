package bg.rezerv.booking.web.dto;

import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.domain.AppointmentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record AppointmentResponse(
        Long id,
        Long salonId,
        Long staffId,
        Long serviceId,
        Long clientUserId,
        Instant startsAt,
        Instant endsAt,
        AppointmentStatus status,
        BigDecimal priceSnapshot,
        String clientNote,
        Instant createdAt) {

    public static AppointmentResponse from(Appointment a) {
        return new AppointmentResponse(
                a.getId(),
                a.getSalonId(),
                a.getStaffId(),
                a.getServiceId(),
                a.getClientUserId(),
                a.getStartsAt(),
                a.getEndsAt(),
                a.getStatus(),
                a.getPriceSnapshot(),
                a.getClientNote(),
                a.getCreatedAt());
    }
}
