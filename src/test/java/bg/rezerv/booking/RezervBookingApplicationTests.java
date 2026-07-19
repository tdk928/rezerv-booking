package bg.rezerv.booking;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RezervBookingApplicationTests {

    @Test
    void contextLoads() {
        // Контекстът стартира срещу PostgreSQL + Redis (Testcontainers) + Flyway миграциите минават.
    }
}
