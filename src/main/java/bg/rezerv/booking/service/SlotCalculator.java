package bg.rezerv.booking.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Свободни слотове на 30-мин grid.
 * Слот е валиден ако полуотвореният интервал {@code [start, start+duration)}
 * се съдържа изцяло в свободен работен интервал.
 */
public final class SlotCalculator {

    public static final int SLOT_MINUTES = 30;

    private SlotCalculator() {
    }

    public record DayHours(int dayOfWeek, LocalTime openTime, LocalTime closeTime) {
    }

    public record TimeRange(LocalDateTime start, LocalDateTime end) {
        public boolean contains(LocalDateTime from, LocalDateTime to) {
            return !from.isBefore(start) && !to.isAfter(end);
        }
    }

    public record SlotCandidate(LocalDateTime startsAt, LocalDateTime endsAt, List<Long> staffIds) {
    }

    public static List<TimeRange> subtractBusy(TimeRange work, List<TimeRange> busy) {
        List<TimeRange> free = new ArrayList<>();
        free.add(work);
        List<TimeRange> sorted = busy.stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(TimeRange::start))
                .toList();
        for (TimeRange b : sorted) {
            List<TimeRange> next = new ArrayList<>();
            for (TimeRange f : free) {
                if (!b.end.isAfter(f.start) || !b.start.isBefore(f.end)) {
                    next.add(f);
                    continue;
                }
                if (b.start.isAfter(f.start)) {
                    next.add(new TimeRange(f.start, min(b.start, f.end)));
                }
                if (b.end.isBefore(f.end)) {
                    next.add(new TimeRange(max(b.end, f.start), f.end));
                }
            }
            free = next.stream()
                    .filter(r -> r.end.isAfter(r.start))
                    .toList();
        }
        return free;
    }

    public static List<LocalDateTime> startsInFreeWindows(List<TimeRange> free,
                                                          int durationMin,
                                                          LocalDateTime notBefore) {
        Duration duration = Duration.ofMinutes(durationMin);
        Duration step = Duration.ofMinutes(SLOT_MINUTES);
        List<LocalDateTime> starts = new ArrayList<>();
        for (TimeRange window : free) {
            LocalDateTime cursor = alignUp(window.start, SLOT_MINUTES);
            if (notBefore != null && cursor.isBefore(notBefore)) {
                cursor = alignUp(notBefore, SLOT_MINUTES);
            }
            while (!cursor.plus(duration).isAfter(window.end)) {
                if (window.contains(cursor, cursor.plus(duration))) {
                    starts.add(cursor);
                }
                cursor = cursor.plus(step);
            }
        }
        return starts;
    }

    /** Групира по start: кои staffIds са свободни за този час. */
    public static List<SlotCandidate> mergeByStart(Map<Long, List<LocalDateTime>> startsByStaff,
                                                   int durationMin) {
        Map<LocalDateTime, List<Long>> staffByStart = new LinkedHashMap<>();
        for (Map.Entry<Long, List<LocalDateTime>> e : startsByStaff.entrySet()) {
            for (LocalDateTime start : e.getValue()) {
                staffByStart.computeIfAbsent(start, k -> new ArrayList<>()).add(e.getKey());
            }
        }
        Duration duration = Duration.ofMinutes(durationMin);
        return staffByStart.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new SlotCandidate(e.getKey(), e.getKey().plus(duration), List.copyOf(e.getValue())))
                .toList();
    }

    public static DayHours hoursForDay(List<DayHours> hours, LocalDate date) {
        int dow = date.getDayOfWeek().getValue();
        return hours.stream().filter(h -> h.dayOfWeek() == dow).findFirst().orElse(null);
    }

    static LocalDateTime alignUp(LocalDateTime dt, int minutes) {
        int minute = dt.getMinute();
        int rem = minute % minutes;
        LocalDateTime base = dt.withSecond(0).withNano(0);
        if (rem == 0 && dt.getSecond() == 0 && dt.getNano() == 0) {
            return base;
        }
        int add = minutes - rem;
        return base.plusMinutes(add).withSecond(0).withNano(0);
    }

    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
