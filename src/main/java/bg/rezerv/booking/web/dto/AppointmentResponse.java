package bg.rezerv.booking.web.dto;

import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.domain.AppointmentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Builder;

@Builder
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
        return builder()
                .id(a.getId())
                .salonId(a.getSalonId())
                .staffId(a.getStaffId())
                .serviceId(a.getServiceId())
                .clientUserId(a.getClientUserId())
                .startsAt(a.getStartsAt())
                .endsAt(a.getEndsAt())
                .status(a.getStatus())
                .priceSnapshot(a.getPriceSnapshot())
                .clientNote(a.getClientNote())
                .createdAt(a.getCreatedAt())
                .build();
    }
}
