package bg.rezerv.booking.web;

import bg.rezerv.booking.service.AvailabilityService;
import bg.rezerv.booking.web.dto.DaySlotsResponse;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/bookings/public")
public class PublicSlotController {

    private final AvailabilityService availabilityService;

    public PublicSlotController(AvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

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
