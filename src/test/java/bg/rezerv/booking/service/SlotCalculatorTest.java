package bg.rezerv.booking.service;

import static org.assertj.core.api.Assertions.assertThat;

import bg.rezerv.booking.service.SlotCalculator.TimeRange;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SlotCalculatorTest {

    @Test
    void subtractBusySplitsWorkWindow() {
        TimeRange work = new TimeRange(
                LocalDateTime.of(2026, 7, 20, 9, 0),
                LocalDateTime.of(2026, 7, 20, 18, 0));
        List<TimeRange> free = SlotCalculator.subtractBusy(work, List.of(
                new TimeRange(LocalDateTime.of(2026, 7, 20, 10, 0), LocalDateTime.of(2026, 7, 20, 13, 0))));

        assertThat(free).containsExactly(
                new TimeRange(LocalDateTime.of(2026, 7, 20, 9, 0), LocalDateTime.of(2026, 7, 20, 10, 0)),
                new TimeRange(LocalDateTime.of(2026, 7, 20, 13, 0), LocalDateTime.of(2026, 7, 20, 18, 0)));
    }

    @Test
    void threeHourServiceBlocksUntilEndExclusive() {
        // 10:00–13:00 busy → next free start can be 13:00
        List<LocalDateTime> starts = SlotCalculator.startsInFreeWindows(
                List.of(new TimeRange(
                        LocalDateTime.of(2026, 7, 20, 13, 0),
                        LocalDateTime.of(2026, 7, 20, 18, 0))),
                60,
                null);
        assertThat(starts.getFirst()).isEqualTo(LocalDateTime.of(2026, 7, 20, 13, 0));
    }

    @Test
    void lastSlotMustFitDurationBeforeClose() {
        // 09–18, duration 180 → last start 15:00
        List<LocalDateTime> starts = SlotCalculator.startsInFreeWindows(
                List.of(new TimeRange(
                        LocalDateTime.of(2026, 7, 20, 9, 0),
                        LocalDateTime.of(2026, 7, 20, 18, 0))),
                180,
                null);
        assertThat(starts.getLast()).isEqualTo(LocalDateTime.of(2026, 7, 20, 15, 0));
        assertThat(starts).doesNotContain(LocalDateTime.of(2026, 7, 20, 15, 30));
    }

    @Test
    void mergeCollectsStaffPerStart() {
        var merged = SlotCalculator.mergeByStart(Map.of(
                1L, List.of(LocalDateTime.of(2026, 7, 20, 9, 0)),
                2L, List.of(LocalDateTime.of(2026, 7, 20, 9, 0), LocalDateTime.of(2026, 7, 20, 9, 30))), 30);
        assertThat(merged.getFirst().staffIds()).containsExactlyInAnyOrder(1L, 2L);
        assertThat(merged).hasSize(2);
    }
}
