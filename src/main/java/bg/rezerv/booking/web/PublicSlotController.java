package bg.rezerv.booking.web;

import bg.rezerv.booking.service.AvailabilityService;
import bg.rezerv.booking.web.dto.DaySlotsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Публични свободни часове. Gateway ги пуска без JWT. */
@Tag(name = "public-slots", description = "Свободни часове преди вход. Без JWT.")
@RestController
@RequestMapping("/bookings/public")
@RequiredArgsConstructor
public class PublicSlotController {

    private final AvailabilityService availabilityService;

    @Operation(summary = "Свободни часове", description = "До един месец напред. staffId стеснява до един служител.")
    @GetMapping("/salons/{salonId}/slots")
    public List<DaySlotsResponse> slots(
            @PathVariable Long salonId,
            @RequestParam Long serviceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long staffId) {
        return availabilityService.listSlots(salonId, serviceId, from, to, staffId);
    }
}
