package bg.rezerv.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bg.rezerv.booking.client.BusinessClient;
import bg.rezerv.booking.client.BusinessClient.NamedLabel;
import bg.rezerv.booking.client.BusinessClient.SalonLabel;
import bg.rezerv.booking.client.BusinessClient.SalonScope;
import bg.rezerv.booking.client.BusinessClient.ScheduleLabels;
import bg.rezerv.booking.client.BusinessClient.ScheduleScope;
import bg.rezerv.booking.client.BusinessClient.StaffScope;
import bg.rezerv.booking.client.CasClient;
import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.domain.AppointmentStatus;
import bg.rezerv.booking.repository.AppointmentRepository;
import bg.rezerv.booking.repository.ReviewRepository;
import bg.rezerv.booking.web.RequestContext;
import bg.rezerv.booking.web.dto.ScheduleResponse;
import bg.rezerv.booking.web.dto.ScheduleResponse.ScheduleView;
import bg.rezerv.booking.web.error.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ScheduleServiceTest {

    @Mock private BusinessClient businessClient;
    @Mock private CasClient casClient;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private ReviewRepository reviewRepository;

    @InjectMocks
    private ScheduleService service;

    @Test
    void clientSeesOnlyOwnAppointmentsSplitIntoUpcomingAndPast() {
        Instant now = Instant.now();
        when(businessClient.fetchScheduleScope(9L)).thenReturn(new ScheduleScope(List.of(), List.of()));
        Appointment upcoming = appointment(1L, 3L, 11L, 7L, 9L, now.plus(1, ChronoUnit.DAYS), now.plus(1, ChronoUnit.DAYS).plus(45, ChronoUnit.MINUTES));
        Appointment past = appointment(2L, 1L, 12L, 1L, 9L, now.minus(3, ChronoUnit.DAYS), now.minus(3, ChronoUnit.DAYS).plus(1, ChronoUnit.HOURS));
        when(appointmentRepository.findByClientUserIdOrderByStartsAtDesc(9L)).thenReturn(List.of(upcoming, past));
        when(businessClient.fetchScheduleLabels(any(), any(), any())).thenReturn(new ScheduleLabels(
                List.of(new SalonLabel(3L, "Barber Bros", "София"), new SalonLabel(1L, "Studio Glamour", "София")),
                List.of(new NamedLabel(7L, "Фейд"), new NamedLabel(1L, "Дамско подстригване")),
                List.of(new NamedLabel(11L, "Георги"), new NamedLabel(12L, "Мария"))));
        when(casClient.lookupUsers(any())).thenReturn(List.of(
                new CasClient.UserSummary(9L, "a@b.c", "Иван", "Иванов")));

        ScheduleResponse schedule = service.schedule(new RequestContext(9L, List.of("CLIENT"), null));

        assertThat(schedule.view()).isEqualTo(ScheduleView.CLIENT);
        assertThat(schedule.salons()).extracting(s -> s.salonName()).containsExactly("Barber Bros", "Studio Glamour");
        assertThat(schedule.salons().getFirst().upcoming()).hasSize(1);
        assertThat(schedule.salons().getFirst().upcoming().getFirst().serviceName()).isEqualTo("Фейд");
        assertThat(schedule.salons().getFirst().past()).isEmpty();
        assertThat(schedule.salons().get(1).past()).hasSize(1);
        assertThat(schedule.salons().get(1).past().getFirst().clientName()).isEqualTo("Иван Иванов");
        verify(appointmentRepository, never()).findBySalonIdInOrderByStartsAtAsc(any());
        verify(appointmentRepository, never()).findByStaffIdInOrderByStartsAtAsc(any());
    }

    @Test
    void staffSeesOnlyAppointmentsAssignedToThem() {
        Instant now = Instant.now();
        when(businessClient.fetchScheduleScope(8L)).thenReturn(new ScheduleScope(
                List.of(),
                List.of(new StaffScope(11L, 3L, "Barber Bros", "Георги Стоянов"))));
        when(appointmentRepository.findByStaffIdInOrderByStartsAtAsc(List.of(11L))).thenReturn(List.of(
                appointment(5L, 3L, 11L, 7L, 20L, now.plus(2, ChronoUnit.HOURS), now.plus(3, ChronoUnit.HOURS))));
        when(businessClient.fetchScheduleLabels(any(), any(), any())).thenReturn(ScheduleLabels.empty());
        when(casClient.lookupUsers(List.of(20L))).thenReturn(List.of(
                new CasClient.UserSummary(20L, "c@b.c", "Петя", "Петрова")));

        ScheduleResponse schedule = service.schedule(new RequestContext(8L, List.of("STAFF", "CLIENT"), null));

        assertThat(schedule.view()).isEqualTo(ScheduleView.STAFF);
        assertThat(schedule.salons()).hasSize(1);
        assertThat(schedule.salons().getFirst().salonName()).isEqualTo("Barber Bros");
        assertThat(schedule.salons().getFirst().upcoming()).extracting(item -> item.clientName())
                .containsExactly("Петя Петрова");
        verify(appointmentRepository).findByStaffIdInOrderByStartsAtAsc(eq(List.of(11L)));
        verify(appointmentRepository).findByClientUserIdOrderByStartsAtDesc(8L);
        assertThat(schedule.visits()).isEmpty();
    }

    @Test
    void ownerSeesEverySalonSeparatedEvenWhenOneHasNoAppointments() {
        Instant now = Instant.now();
        when(businessClient.fetchScheduleScope(1L)).thenReturn(new ScheduleScope(
                List.of(
                        new SalonScope(1L, "Studio Glamour", "София", "Гламур Груп"),
                        new SalonScope(2L, "Nails & Beauty", "София", "Гламур Груп")),
                List.of(new StaffScope(11L, 1L, "Studio Glamour", "Мария"))));
        when(appointmentRepository.findBySalonIdInOrderByStartsAtAsc(List.of(1L, 2L))).thenReturn(List.of(
                appointment(9L, 1L, 11L, 1L, 30L, now.minus(2, ChronoUnit.DAYS), now.minus(2, ChronoUnit.DAYS).plus(1, ChronoUnit.HOURS))));
        when(businessClient.fetchScheduleLabels(any(), any(), any())).thenReturn(ScheduleLabels.empty());
        when(casClient.lookupUsers(any())).thenReturn(List.of());

        ScheduleResponse schedule = service.schedule(new RequestContext(1L, List.of("BUSINESS_OWNER", "CLIENT"), 1L));

        assertThat(schedule.view()).isEqualTo(ScheduleView.OWNER);
        assertThat(schedule.salons()).extracting(s -> s.salonName()).containsExactly("Studio Glamour", "Nails & Beauty");
        assertThat(schedule.salons().getFirst().past()).hasSize(1);
        assertThat(schedule.salons().getFirst().past().getFirst().clientName()).isEqualTo("Клиент");
        assertThat(schedule.salons().get(1).upcoming()).isEmpty();
        assertThat(schedule.salons().get(1).past()).isEmpty();
        verify(appointmentRepository, never()).findByStaffIdInOrderByStartsAtAsc(any());
    }

    @Test
    void salonLabelsAndClientNamesLoadAtTheSameTime() {
        Instant now = Instant.now();
        when(businessClient.fetchScheduleScope(9L)).thenReturn(new ScheduleScope(List.of(), List.of()));
        when(appointmentRepository.findByClientUserIdOrderByStartsAtDesc(9L)).thenReturn(List.of(
                appointment(1L, 3L, 11L, 7L, 9L, now.plus(1, ChronoUnit.DAYS),
                        now.plus(1, ChronoUnit.DAYS).plus(30, ChronoUnit.MINUTES))));
        AtomicInteger inFlight = new AtomicInteger();
        AtomicInteger maxInFlight = new AtomicInteger();
        when(businessClient.fetchScheduleLabels(any(), any(), any())).thenAnswer(invocation -> {
            hold(inFlight, maxInFlight);
            return new ScheduleLabels(
                    List.of(new SalonLabel(3L, "Barber Bros", "София")),
                    List.of(new NamedLabel(7L, "Фейд")),
                    List.of(new NamedLabel(11L, "Георги")));
        });
        when(casClient.lookupUsers(any())).thenAnswer(invocation -> {
            hold(inFlight, maxInFlight);
            return List.of(new CasClient.UserSummary(9L, "a@b.c", "Иван", "Иванов"));
        });

        ScheduleResponse schedule = service.schedule(new RequestContext(9L, List.of("CLIENT"), null));

        assertThat(maxInFlight.get()).isEqualTo(2);
        assertThat(schedule.salons().getFirst().upcoming().getFirst().serviceName()).isEqualTo("Фейд");
        assertThat(schedule.salons().getFirst().upcoming().getFirst().clientName()).isEqualTo("Иван Иванов");
    }

    @Test
    void userWithoutAScheduleRoleIsForbidden() {
        when(businessClient.fetchScheduleScope(4L)).thenReturn(new ScheduleScope(List.of(), List.of()));

        assertThatThrownBy(() -> service.schedule(new RequestContext(4L, List.of("PLATFORM_ADMIN"), null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).code())
                .isEqualTo("FORBIDDEN");
    }

    private static void hold(AtomicInteger inFlight, AtomicInteger maxInFlight) {
        int now = inFlight.incrementAndGet();
        maxInFlight.accumulateAndGet(now, Math::max);
        try {
            Thread.sleep(80);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            inFlight.decrementAndGet();
        }
    }

    private static Appointment appointment(Long id, Long salonId, Long staffId, Long serviceId, Long clientId,
                                           Instant startsAt, Instant endsAt) {
        return Appointment.builder()
                .id(id)
                .salonId(salonId)
                .staffId(staffId)
                .serviceId(serviceId)
                .clientUserId(clientId)
                .startsAt(startsAt)
                .endsAt(endsAt)
                .status(AppointmentStatus.BOOKED)
                .priceSnapshot(new BigDecimal("35.00"))
                .createdAt(startsAt)
                .build();
    }
}
