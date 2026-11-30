package bg.rezerv.booking.web.dto;

import bg.rezerv.booking.domain.Review;
import java.time.Instant;

public record ReviewResponse(
        Long id,
        Long appointmentId,
        int rating,
        String comment,
        Instant createdAt) {

    public static ReviewResponse from(Review review) {
        return new ReviewResponse(
                review.getId(),
                review.getAppointmentId(),
                review.getRating(),
                review.getComment(),
                review.getCreatedAt());
    }
}
