package bg.rezerv.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import bg.rezerv.booking.client.BusinessClient;
import bg.rezerv.booking.repository.AppointmentRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AvailabilityServiceTest {

    @Mock private BusinessClient businessClient;
    @Mock private AppointmentRepository appointmentRepository;

    @InjectMocks
    private AvailabilityService service;

    @Test
    void slotContainsAvailableStaffIdsAndDisplayNames() {
        LocalDate date = LocalDate.now(BookingHorizon.ZONE).plusDays(1);
        int dayOfWeek = date.getDayOfWeek().getValue();
        var hours = List.of(new BusinessClient.DayHours(
                dayOfWeek, LocalTime.of(9, 0), LocalTime.of(10, 0)));
        when(businessClient.fetchAvailability(7L, date, date))
                .thenReturn(new BusinessClient.AvailabilityContext(
                        7L,
                        "Europe/Sofia",
                        hours,
                        List.of(),
                        List.of(new BusinessClient.StaffAvailability(
                                11L, "Иван Иванов", List.of(15L), List.of(), List.of())),
                        List.of(new BusinessClient.ServiceInfo(
                                15L, "Подстригване", 30, BigDecimal.valueOf(20), true))));
        when(appointmentRepository.findOverlapping(anyList(), any(), any(), any()))
                .thenReturn(List.of());

        var days = service.listSlots(7L, 15L, date, date, null);

        assertThat(days).hasSize(1);
        assertThat(days.getFirst().slots()).isNotEmpty();
        assertThat(days.getFirst().slots().getFirst().staffIds()).containsExactly(11L);
        assertThat(days.getFirst().slots().getFirst().staff())
                .containsExactly(new bg.rezerv.booking.web.dto.StaffOptionResponse(11L, "Иван Иванов"));
    }
}
