package bg.rezerv.booking.service;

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
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Една оценка на приключен час. Без редакция. Колега от същата фирма не оценява. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewService {

    private final AppointmentRepository appointmentRepository;
    private final ReviewRepository reviewRepository;
    private final BusinessClient businessClient;

    @Transactional
    public ReviewResponse create(RequestContext ctx, Long appointmentId, CreateReviewRequest request) {
        RequestContext.requireAuthenticated(ctx);
        log.info("Review start userId={} appointmentId={} rating={}", ctx.userId(), appointmentId, request.rating());
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND",
                        "Резервацията не е намерена"));
        log.info("Review appointment id={} status={} clientUserId={} salonId={}",
                appointment.getId(), appointment.getStatus(), appointment.getClientUserId(), appointment.getSalonId());
        if (!ctx.userId().equals(appointment.getClientUserId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_APPOINTMENT_CLIENT",
                    "Само клиентът на този час може да остави оценка");
        }
        if (appointment.getStatus() != AppointmentStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_NOT_COMPLETED",
                    "Оценка се оставя само за приключен час");
        }
        if (reviewRepository.findByAppointmentId(appointmentId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "REVIEW_ALREADY_EXISTS",
                    "Този час вече има оценка");
        }
        if (businessClient.isColleague(appointment.getSalonId(), ctx.userId())) {
            log.info("Review rejected colleague userId={} salonId={}", ctx.userId(), appointment.getSalonId());
            throw new ApiException(HttpStatus.FORBIDDEN, "CANNOT_RATE_COLLEAGUE",
                    "Не може да оценявате колега от същата фирма");
        }
        String comment = request.comment() == null || request.comment().isBlank() ? null : request.comment().strip();
        Review review = reviewRepository.save(Review.builder()
                .appointmentId(appointment.getId())
                .salonId(appointment.getSalonId())
                .clientUserId(ctx.userId())
                .rating(request.rating().shortValue())
                .comment(comment)
                .createdAt(Instant.now())
                .build());
        reviewRepository.flush();
        log.info("Review saved id={} appointmentId={}", review.getId(), appointmentId);
        try {
            businessClient.addRating(appointment.getSalonId(), request.rating());
        } catch (RuntimeException ex) {
            reviewRepository.delete(review);
            log.error("Salon rating update failed salonId={} reviewId={}", appointment.getSalonId(), review.getId(), ex);
            throw ex;
        }
        log.info("Review published id={} salonId={} rating={}", review.getId(), appointment.getSalonId(), request.rating());
        return ReviewResponse.from(review);
    }

    /** Втори запис за същия час, ако две заявки минат проверката заедно. */
    @Transactional
    public ReviewResponse createSafely(RequestContext ctx, Long appointmentId, CreateReviewRequest request) {
        try {
            return create(ctx, appointmentId, request);
        } catch (DataIntegrityViolationException ex) {
            log.info("Review already stored appointmentId={}", appointmentId);
            throw new ApiException(HttpStatus.CONFLICT, "REVIEW_ALREADY_EXISTS",
                    "Този час вече има оценка");
        }
    }
}
