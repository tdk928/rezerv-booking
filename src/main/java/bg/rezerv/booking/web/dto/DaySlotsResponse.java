package bg.rezerv.booking.web.dto;

import java.time.LocalDate;
import java.util.List;

public record DaySlotsResponse(LocalDate date, List<SlotResponse> slots) {
}
