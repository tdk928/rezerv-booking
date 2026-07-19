package bg.rezerv.booking.service;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Хоризонт за резервации: от {@code today} до същата календарна дата следващия месец включително
 * (пример: 19 юли → 19 август). Часова зона: Europe/Sofia.
 */
public final class BookingHorizon {

    public static final ZoneId ZONE = ZoneId.of("Europe/Sofia");

    private BookingHorizon() {
    }

    public static LocalDate latestBookableDate(LocalDate today) {
        return today.plusMonths(1);
    }

    public static boolean isDateBookable(LocalDate date, LocalDate today) {
        if (date == null || today == null) {
            return false;
        }
        return !date.isBefore(today) && !date.isAfter(latestBookableDate(today));
    }
}
