package bg.rezerv.booking.web.dto;

import java.time.Instant;
import java.util.List;

public record SlotResponse(
        Instant startsAt,
        Instant endsAt,
        List<Long> staffIds,
        List<StaffOptionResponse> staff) {
}
