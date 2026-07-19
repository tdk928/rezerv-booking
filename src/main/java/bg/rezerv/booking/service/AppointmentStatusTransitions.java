package bg.rezerv.booking.service;

import bg.rezerv.booking.domain.AppointmentStatus;
import java.util.EnumSet;
import java.util.Set;

/** Разрешени преходи на статус за резервация. */
public final class AppointmentStatusTransitions {

    private AppointmentStatusTransitions() {
    }

    public static boolean canTransition(AppointmentStatus from, AppointmentStatus to) {
        if (from == null || to == null || from == to) {
            return false;
        }
        return switch (from) {
            case BOOKED -> Set.of(
                    AppointmentStatus.COMPLETED,
                    AppointmentStatus.NO_SHOW,
                    AppointmentStatus.CANCELLED).contains(to);
            case COMPLETED, NO_SHOW, CANCELLED -> false;
        };
    }

    public static Set<AppointmentStatus> allowedFrom(AppointmentStatus from) {
        return EnumSet.allOf(AppointmentStatus.class).stream()
                .filter(to -> canTransition(from, to))
                .collect(java.util.stream.Collectors.toCollection(() -> EnumSet.noneOf(AppointmentStatus.class)));
    }
}
