package bg.rezerv.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bg.rezerv.booking.client.BusinessClient;
import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.domain.AppointmentStatus;
import bg.rezerv.booking.domain.Review;
import bg.rezerv.booking.repository.AppointmentRepository;
import bg.rezerv.booking.repository.ReviewRepository;
import bg.rezerv.booking.web.RequestContext;
import bg.rezerv.booking.web.dto.CreateReviewRequest;
import bg.rezerv.booking.web.dto.ReviewResponse;
import bg.rezerv.booking.web.error.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private BusinessClient businessClient;

    @InjectMocks
    private ReviewService service;

    @Test
    void clientRatesACompletedVisitOnce() {
        when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appointment(AppointmentStatus.COMPLETED, 9L)));
        when(reviewRepository.findByAppointmentId(4L)).thenReturn(Optional.empty());
        when(businessClient.isColleague(3L, 9L)).thenReturn(false);
        when(reviewRepository.save(any())).thenAnswer(invocation -> {
            Review review = invocation.getArgument(0);
            review.setId(15L);
            return review;
        });

        ReviewResponse response = service.create(
                new RequestContext(9L, List.of("CLIENT"), null),
                4L,
                new CreateReviewRequest(5, "  Много добро  "));

        assertThat(response.id()).isEqualTo(15L);
        assertThat(response.rating()).isEqualTo(5);
        assertThat(response.comment()).isEqualTo("Много добро");
        verify(businessClient).addRating(3L, 5);
        verify(reviewRepository, never()).delete(any());
    }

    @Test
    void staffOfAnotherCompanyCanRateAsTheClient() {
        when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appointment(AppointmentStatus.COMPLETED, 8L)));
        when(reviewRepository.findByAppointmentId(4L)).thenReturn(Optional.empty());
        when(businessClient.isColleague(3L, 8L)).thenReturn(false);
        when(reviewRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(new RequestContext(8L, List.of("STAFF", "CLIENT"), null), 4L, new CreateReviewRequest(4, null));

        verify(businessClient).addRating(3L, 4);
    }

    @Test
    void bookedVisitCannotBeRated() {
        when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appointment(AppointmentStatus.BOOKED, 9L)));

        assertThatThrownBy(() -> service.create(client(), 4L, new CreateReviewRequest(5, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).code())
                .isEqualTo("APPOINTMENT_NOT_COMPLETED");
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void secondRatingIsRejected() {
        when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appointment(AppointmentStatus.COMPLETED, 9L)));
        when(reviewRepository.findByAppointmentId(4L)).thenReturn(Optional.of(Review.builder()
                .id(1L)
                .appointmentId(4L)
                .salonId(3L)
                .clientUserId(9L)
                .rating((short) 5)
                .createdAt(Instant.now())
                .build()));

        assertThatThrownBy(() -> service.create(client(), 4L, new CreateReviewRequest(3, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).code())
                .isEqualTo("REVIEW_ALREADY_EXISTS");
        verify(businessClient, never()).isColleague(any(), any());
    }

    @Test
    void anotherUserCannotRate() {
        when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appointment(AppointmentStatus.COMPLETED, 9L)));

        assertThatThrownBy(() -> service.create(
                new RequestContext(2L, List.of("CLIENT"), null), 4L, new CreateReviewRequest(5, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).code())
                .isEqualTo("NOT_APPOINTMENT_CLIENT");
    }

    @Test
    void colleagueOfTheSameCompanyCannotRate() {
        when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appointment(AppointmentStatus.COMPLETED, 8L)));
        when(reviewRepository.findByAppointmentId(4L)).thenReturn(Optional.empty());
        when(businessClient.isColleague(3L, 8L)).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                new RequestContext(8L, List.of("STAFF", "CLIENT"), null), 4L, new CreateReviewRequest(5, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).code())
                .isEqualTo("CANNOT_RATE_COLLEAGUE");
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void failedSalonUpdateRemovesTheReview() {
        when(appointmentRepository.findById(4L)).thenReturn(Optional.of(appointment(AppointmentStatus.COMPLETED, 9L)));
        when(reviewRepository.findByAppointmentId(4L)).thenReturn(Optional.empty());
        when(businessClient.isColleague(3L, 9L)).thenReturn(false);
        when(reviewRepository.save(any())).thenAnswer(invocation -> {
            Review review = invocation.getArgument(0);
            review.setId(15L);
            return review;
        });
        org.mockito.Mockito.doThrow(new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY,
                "BUSINESS_UNAVAILABLE", "Неуспешна връзка с business")).when(businessClient).addRating(3L, 5);

        assertThatThrownBy(() -> service.create(client(), 4L, new CreateReviewRequest(5, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).code())
                .isEqualTo("BUSINESS_UNAVAILABLE");
        verify(reviewRepository).delete(any());
    }

    private static RequestContext client() {
        return new RequestContext(9L, List.of("CLIENT"), null);
    }

    private static Appointment appointment(AppointmentStatus status, Long clientUserId) {
        return Appointment.builder()
                .id(4L)
                .salonId(3L)
                .staffId(11L)
                .serviceId(7L)
                .clientUserId(clientUserId)
                .startsAt(Instant.parse("2026-08-01T07:00:00Z"))
                .endsAt(Instant.parse("2026-08-01T08:00:00Z"))
                .status(status)
                .priceSnapshot(new BigDecimal("35.00"))
                .createdAt(Instant.parse("2026-08-01T06:00:00Z"))
                .build();
    }
}
