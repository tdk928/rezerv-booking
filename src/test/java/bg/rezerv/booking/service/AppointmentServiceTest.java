package bg.rezerv.booking.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import bg.rezerv.booking.client.BusinessClient;
import bg.rezerv.booking.repository.AppointmentRepository;
import bg.rezerv.booking.repository.AppointmentStatusHistoryRepository;
import bg.rezerv.booking.web.RequestContext;
import bg.rezerv.booking.web.dto.CreateAppointmentRequest;
import bg.rezerv.booking.web.error.ApiException;
import java.time.Instant;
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
}
