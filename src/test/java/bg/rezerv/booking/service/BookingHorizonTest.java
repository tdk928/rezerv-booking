package bg.rezerv.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BookingHorizonTest {

    @Test
    void latestBookableDate_isSameDayNextMonth() {
        assertEquals(LocalDate.of(2026, 8, 19), BookingHorizon.latestBookableDate(LocalDate.of(2026, 7, 19)));
    }

    @Test
    void latestBookableDate_handlesEndOfMonth() {
        // 31 ян → 28/29 фев според java.time plusMonths
        assertEquals(LocalDate.of(2026, 2, 28), BookingHorizon.latestBookableDate(LocalDate.of(2026, 1, 31)));
    }

    @Test
    void isDateBookable_includesTodayAndHorizonEnd() {
        LocalDate today = LocalDate.of(2026, 7, 19);
        assertTrue(BookingHorizon.isDateBookable(today, today));
        assertTrue(BookingHorizon.isDateBookable(LocalDate.of(2026, 8, 19), today));
        assertFalse(BookingHorizon.isDateBookable(LocalDate.of(2026, 8, 20), today));
        assertFalse(BookingHorizon.isDateBookable(LocalDate.of(2026, 7, 18), today));
    }
}
