package bg.rezerv.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bg.rezerv.booking.client.BusinessClient;
import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.repository.AppointmentRepository;
import bg.rezerv.booking.repository.AppointmentStatusHistoryRepository;
import bg.rezerv.booking.web.RequestContext;
import bg.rezerv.booking.web.dto.CreateAppointmentRequest;
import bg.rezerv.booking.web.dto.DaySlotsResponse;
import bg.rezerv.booking.web.dto.SlotResponse;
import bg.rezerv.booking.web.error.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    @Mock private AvailabilityService availabilityService;
    @Mock private BusinessClient businessClient;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentStatusHistoryRepository historyRepository;
    @Mock private SlotLockService slotLockService;

    @InjectMocks
    private AppointmentService service;

    @Test
    void createRequiresClientRole() {
        RequestContext owner = new RequestContext(1L, List.of("BUSINESS_OWNER"), 1L);
        assertThatThrownBy(() -> service.create(owner, new CreateAppointmentRequest(
                1L, 2L, null, Instant.now().plusSeconds(3600), null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).code())
                .isEqualTo("FORBIDDEN");
    }

    @Test
    void createRequiresExactlyOneSelectedStaffMember() {
        RequestContext client = new RequestContext(9L, List.of("CLIENT"), null);

        assertThatThrownBy(() -> service.create(client, new CreateAppointmentRequest(
                1L, 2L, null, Instant.now().plusSeconds(3600), null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).code())
                .isEqualTo("STAFF_REQUIRED");
    }

    @Test
    void createBooksWithSelectedAvailableStaffMember() throws Exception {
        RequestContext client = new RequestContext(9L, List.of("CLIENT"), null);
        Instant startsAt = Instant.now().plusSeconds(86_400);
        LocalDate date = LocalDate.ofInstant(startsAt, BookingHorizon.ZONE);
        SlotResponse slot = new SlotResponse(
                startsAt, startsAt.plusSeconds(3600), List.of(11L, 12L), List.of());
        when(availabilityService.listSlots(1L, 2L, date, date, 11L))
                .thenReturn(List.of(new DaySlotsResponse(date, List.of(slot))));
        when(businessClient.fetchAvailability(1L, date, date))
                .thenReturn(new BusinessClient.AvailabilityContext(
                        1L,
                        "Europe/Sofia",
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(new BusinessClient.ServiceInfo(
                                2L, "Масаж", 60, BigDecimal.valueOf(50), true))));
        when(slotLockService.lock(11L, startsAt)).thenReturn(() -> { });
        when(appointmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(client, new CreateAppointmentRequest(
                1L, 2L, 11L, startsAt, "До скоро"));

        assertThat(response.staffId()).isEqualTo(11L);
        verify(appointmentRepository).save(
                org.mockito.ArgumentMatchers.argThat((Appointment appointment) ->
                        appointment.getStaffId().equals(11L)));
    }
}
