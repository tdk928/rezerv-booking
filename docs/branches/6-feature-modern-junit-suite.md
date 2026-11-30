# feature/modern-junit-suite

## Цел
Правилата на резервацията като чисти функции, във формат за interview.

## Направено
- `BookingRulesExamplesTest`.
- Хоризонт: `@MethodSource` таблица, включително 29 февруари и 28 февруари.
- Статуси: `@EnumSource` — BOOKED може към COMPLETED, NO_SHOW и CANCELLED; крайните статуси не мърдат.
- Мрежа от 30 мин: зает интервал 10:00–10:30 цепи сутринта и маха само припокрития слот.
- Characterization на HTTP от предишния бранч остава.

## Как се тества
```bash
mvn -q -Dtest=BookingRulesExamplesTest test
```
