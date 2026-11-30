package bg.rezerv.booking.web;

import bg.rezerv.booking.service.AppointmentService;
import bg.rezerv.booking.service.ScheduleService;
import bg.rezerv.booking.web.dto.AppointmentResponse;
import bg.rezerv.booking.web.dto.CreateAppointmentRequest;
import bg.rezerv.booking.web.dto.ScheduleResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/bookings")
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final ScheduleService scheduleService;

    public AppointmentController(AppointmentService appointmentService, ScheduleService scheduleService) {
        this.appointmentService = appointmentService;
        this.scheduleService = scheduleService;
    }

    @GetMapping("/schedule")
    public ScheduleResponse schedule(HttpServletRequest request) {
        return scheduleService.schedule(RequestContext.fromAttribute(request));
    }

    @PostMapping("/appointments")
    public AppointmentResponse create(HttpServletRequest request,
                                      @Valid @RequestBody CreateAppointmentRequest body) {
        return appointmentService.create(RequestContext.requireClient(request), body);
    }

    @GetMapping("/appointments/mine")
    public List<AppointmentResponse> mine(HttpServletRequest request) {
        return appointmentService.myAppointments(RequestContext.requireClient(request));
    }

    @PostMapping("/appointments/{id}/complete")
    public AppointmentResponse complete(HttpServletRequest request, @PathVariable Long id) {
        return appointmentService.complete(RequestContext.fromAttribute(request), id);
    }

    @PostMapping("/appointments/{id}/no-show")
    public AppointmentResponse noShow(HttpServletRequest request, @PathVariable Long id) {
        return appointmentService.noShow(RequestContext.fromAttribute(request), id);
    }

    @PostMapping("/appointments/{id}/cancel")
    public AppointmentResponse cancel(HttpServletRequest request, @PathVariable Long id) {
        return appointmentService.cancel(RequestContext.fromAttribute(request), id);
    }
}
