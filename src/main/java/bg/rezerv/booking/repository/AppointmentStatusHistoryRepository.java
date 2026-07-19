package bg.rezerv.booking.repository;

import bg.rezerv.booking.domain.AppointmentStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentStatusHistoryRepository extends JpaRepository<AppointmentStatusHistory, Long> {
}
