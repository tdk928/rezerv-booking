# feature/modern-junit-suite

## Цел
Правилата на резервацията като чисти функции, във формат за interview.

## Направено
- `BookingRulesExamplesTest`.
- Хоризонт: `@MethodSource` таблица, включително 29 февруари и 28 февруари.
- Статуси: `@EnumSource` — BOOKED може към COMPLETED, NO_SHOW и CANCELLED; крайните статуси не мърдат.
- Мрежа от 30 мин: зает интервал 10:00–10:30 цепи сутринта и маха само припокрития слот.
- Characterization на HTTP от предишния бранч остава.
- `BookingFlowIntegrationTest`: `POST /appointments` пише реда в PostgreSQL, заключва слота през Redis и вторият опит е 409 `SLOT_UNAVAILABLE`. След това графикът показва часа само на клиента, на служителя с този `staffId` и на собственика на салона.

## Как се тества
```bash
mvn -q -Dtest=BookingRulesExamplesTest,BookingFlowIntegrationTest test
```
