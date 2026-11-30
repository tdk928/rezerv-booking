package bg.rezerv.booking.repository;

import bg.rezerv.booking.domain.Review;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    Optional<Review> findByAppointmentId(Long appointmentId);

    List<Review> findByAppointmentIdIn(Collection<Long> appointmentIds);
}
