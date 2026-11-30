package bg.rezerv.booking.service;

import static org.assertj.core.api.Assertions.assertThat;

import bg.rezerv.booking.domain.AppointmentStatus;
import bg.rezerv.booking.service.SlotCalculator.TimeRange;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Пример за interview: правилата на резервацията са чисти функции.
 * Хоризонтът е таблица, статусите са {@code @EnumSource}, слотовете са един ясен пример.
 */
@DisplayName("Booking rules")
class BookingRulesExamplesTest {

    @Nested
    @DisplayName("horizon")
    class Horizon {

        @ParameterizedTest(name = "{0}")
        @MethodSource("bg.rezerv.booking.service.BookingRulesExamplesTest#horizons")
        void latestBookableDayIsTheSameDayNextMonth(HorizonCase horizonCase) {
            assertThat(BookingHorizon.latestBookableDate(horizonCase.today())).isEqualTo(horizonCase.latest());
        }

        @Test
        @DisplayName("today and the last day are bookable, the day after is not")
        void inclusiveRange() {
            LocalDate today = LocalDate.of(2026, 7, 19);

            assertThat(BookingHorizon.isDateBookable(today, today)).isTrue();
            assertThat(BookingHorizon.isDateBookable(LocalDate.of(2026, 8, 19), today)).isTrue();
            assertThat(BookingHorizon.isDateBookable(LocalDate.of(2026, 8, 20), today)).isFalse();
            assertThat(BookingHorizon.isDateBookable(today.minusDays(1), today)).isFalse();
            assertThat(BookingHorizon.isDateBookable(null, today)).isFalse();
        }
    }

    @Nested
    @DisplayName("status machine")
    class StatusMachine {

        @ParameterizedTest(name = "BOOKED can become {0}")
        @EnumSource(value = AppointmentStatus.class, names = {"COMPLETED", "NO_SHOW", "CANCELLED"})
        void bookedCanMoveForward(AppointmentStatus target) {
            assertThat(AppointmentStatusTransitions.canTransition(AppointmentStatus.BOOKED, target)).isTrue();
        }

        @ParameterizedTest(name = "{0} is final")
        @EnumSource(value = AppointmentStatus.class, names = "BOOKED", mode = EnumSource.Mode.EXCLUDE)
        void terminalStatusesDoNotMove(AppointmentStatus from) {
            assertThat(AppointmentStatusTransitions.allowedFrom(from)).isEmpty();
        }

        @Test
        @DisplayName("a status does not transition to itself")
        void sameStatusIsNotATransition() {
            assertThat(AppointmentStatusTransitions.canTransition(AppointmentStatus.BOOKED, AppointmentStatus.BOOKED))
                    .isFalse();
        }
    }

    @Nested
    @DisplayName("30-minute grid")
    class Grid {

        @Test
        @DisplayName("a busy half hour splits the morning and drops the slot that would overlap it")
        void busyIntervalRemovesOnlyTheOverlappingSlot() {
            LocalDate monday = LocalDate.of(2026, 12, 7);
            TimeRange work = new TimeRange(at(monday, 9, 0), at(monday, 12, 0));
            TimeRange busy = new TimeRange(at(monday, 10, 0), at(monday, 10, 30));

            List<TimeRange> free = SlotCalculator.subtractBusy(work, List.of(busy));

            assertThat(free).containsExactly(
                    new TimeRange(at(monday, 9, 0), at(monday, 10, 0)),
                    new TimeRange(at(monday, 10, 30), at(monday, 12, 0)));
            assertThat(SlotCalculator.startsInFreeWindows(free, 30, null)).containsExactly(
                    at(monday, 9, 0),
                    at(monday, 9, 30),
                    at(monday, 10, 30),
                    at(monday, 11, 0),
                    at(monday, 11, 30));
        }
    }

    static Stream<HorizonCase> horizons() {
        return Stream.of(
                new HorizonCase("19 July opens through 19 August", LocalDate.of(2026, 7, 19), LocalDate.of(2026, 8, 19)),
                new HorizonCase("31 January in a leap year opens through 29 February", LocalDate.of(2024, 1, 31), LocalDate.of(2024, 2, 29)),
                new HorizonCase("31 January otherwise opens through 28 February", LocalDate.of(2025, 1, 31), LocalDate.of(2025, 2, 28)));
    }

    private static LocalDateTime at(LocalDate date, int hour, int minute) {
        return date.atTime(hour, minute);
    }

    record HorizonCase(String name, LocalDate today, LocalDate latest) {
        @Override
        public String toString() {
            return name;
        }
    }
}
