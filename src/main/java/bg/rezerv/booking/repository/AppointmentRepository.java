package bg.rezerv.booking.repository;

import bg.rezerv.booking.domain.Appointment;
import bg.rezerv.booking.domain.AppointmentStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    @Query("""
            SELECT a FROM Appointment a
            WHERE a.staffId IN :staffIds
              AND a.status = :status
              AND a.startsAt < :to
              AND a.endsAt > :from
            ORDER BY a.staffId ASC, a.startsAt ASC
            """)
    List<Appointment> findOverlapping(@Param("staffIds") Collection<Long> staffIds,
                                      @Param("status") AppointmentStatus status,
                                      @Param("from") Instant from,
                                      @Param("to") Instant to);

    List<Appointment> findByClientUserIdOrderByStartsAtDesc(Long clientUserId);

    List<Appointment> findBySalonIdInOrderByStartsAtAsc(Collection<Long> salonIds);

    List<Appointment> findByStaffIdInOrderByStartsAtAsc(Collection<Long> staffIds);
}
