package bg.rezerv.booking.web;

import bg.rezerv.booking.service.AppointmentService;
import bg.rezerv.booking.service.ReviewService;
import bg.rezerv.booking.service.ScheduleService;
import bg.rezerv.booking.web.dto.AppointmentResponse;
import bg.rezerv.booking.web.dto.CreateAppointmentRequest;
import bg.rezerv.booking.web.dto.CreateReviewRequest;
import bg.rezerv.booking.web.dto.ReviewResponse;
import bg.rezerv.booking.web.dto.ScheduleResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** График, запазване и смяна на статус на час. */
@Tag(name = "bookings", description = "Часовете на влезлия потребител. Клиентът вижда своите, служителят своите клиенти, собственикът обектите си.")
@SecurityRequirement(name = "bearer")
@RestController
@RequestMapping("/bookings")
@RequiredArgsConstructor
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final ScheduleService scheduleService;
    private final ReviewService reviewService;

    @Operation(summary = "График", description = "Предстоящи и минали часове според ролята. Собственик с няколко обекта ги получава разделени.")
    @GetMapping("/schedule")
    public ScheduleResponse schedule(HttpServletRequest request) {
        return scheduleService.schedule(RequestContext.fromAttribute(request));
    }

    @Operation(summary = "Запазва час", description = "Само клиент, за един свободен слот и избран служител. Повторен слот е 409.")
    @PostMapping("/appointments")
    public AppointmentResponse create(HttpServletRequest request,
                                      @Valid @RequestBody CreateAppointmentRequest body) {
        return appointmentService.create(RequestContext.requireClient(request), body);
    }

    @Operation(summary = "Моите резервации", description = "Само часовете на текущия клиент.")
    @GetMapping("/appointments/mine")
    public List<AppointmentResponse> mine(HttpServletRequest request) {
        return appointmentService.myAppointments(RequestContext.requireClient(request));
    }

    @Operation(summary = "Маркира часа като приключен", description = "Собственик или служител на обекта.")
    @PostMapping("/appointments/{id}/complete")
    public AppointmentResponse complete(HttpServletRequest request, @PathVariable Long id) {
        return appointmentService.complete(RequestContext.fromAttribute(request), id);
    }

    @Operation(summary = "Клиентът не е дошъл", description = "Собственик или служител на обекта.")
    @PostMapping("/appointments/{id}/no-show")
    public AppointmentResponse noShow(HttpServletRequest request, @PathVariable Long id) {
        return appointmentService.noShow(RequestContext.fromAttribute(request), id);
    }

    @Operation(summary = "Оставя оценка", description = "Само клиентът на приключен час, веднъж, без редакция. Колега от същата фирма не може.")
    @PostMapping("/appointments/{id}/review")
    public ReviewResponse review(HttpServletRequest request,
                                 @PathVariable Long id,
                                 @Valid @RequestBody CreateReviewRequest body) {
        return reviewService.createSafely(RequestContext.fromAttribute(request), id, body);
    }

    @Operation(summary = "Отказва часа", description = "Клиентът, собственикът или служител на обекта.")
    @PostMapping("/appointments/{id}/cancel")
    public AppointmentResponse cancel(HttpServletRequest request, @PathVariable Long id) {
        return appointmentService.cancel(RequestContext.fromAttribute(request), id);
    }
}
