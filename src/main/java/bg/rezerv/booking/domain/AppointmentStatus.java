package bg.rezerv.booking.domain;

/**
 * Жизнен цикъл на резервация:
 * <ul>
 *   <li>{@link #BOOKED} — клиентът е запазил час</li>
 *   <li>{@link #COMPLETED} — дошъл е и услугата е изпълнена (маркира staff/owner)</li>
 *   <li>{@link #NO_SHOW} — не се е явил</li>
 *   <li>{@link #CANCELLED} — отменена преди посещението</li>
 * </ul>
 */
public enum AppointmentStatus {
    BOOKED,
    COMPLETED,
    NO_SHOW,
    CANCELLED
}
