package bg.rezerv.booking.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record CreateAppointmentRequest(
        @NotNull Long salonId,
        @NotNull Long serviceId,
        @NotNull Long staffId,
        @NotNull Instant startsAt,
        @Size(max = 1000) String clientNote) {
}
