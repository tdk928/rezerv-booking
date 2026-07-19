package bg.rezerv.booking.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import bg.rezerv.booking.domain.AppointmentStatus;
import org.junit.jupiter.api.Test;

class AppointmentStatusTransitionsTest {

    @Test
    void bookedCanBecomeCompletedNoShowOrCancelled() {
        assertTrue(AppointmentStatusTransitions.canTransition(AppointmentStatus.BOOKED, AppointmentStatus.COMPLETED));
        assertTrue(AppointmentStatusTransitions.canTransition(AppointmentStatus.BOOKED, AppointmentStatus.NO_SHOW));
        assertTrue(AppointmentStatusTransitions.canTransition(AppointmentStatus.BOOKED, AppointmentStatus.CANCELLED));
    }

    @Test
    void terminalStatusesHaveNoFurtherTransitions() {
        assertFalse(AppointmentStatusTransitions.canTransition(AppointmentStatus.COMPLETED, AppointmentStatus.NO_SHOW));
        assertFalse(AppointmentStatusTransitions.canTransition(AppointmentStatus.NO_SHOW, AppointmentStatus.COMPLETED));
        assertFalse(AppointmentStatusTransitions.canTransition(AppointmentStatus.CANCELLED, AppointmentStatus.BOOKED));
    }

    @Test
    void sameStatusIsNotATransition() {
        assertFalse(AppointmentStatusTransitions.canTransition(AppointmentStatus.BOOKED, AppointmentStatus.BOOKED));
    }
}
