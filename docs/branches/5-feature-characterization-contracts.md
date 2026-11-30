# feature/characterization-contracts

## Цел
Да заключим JSON-а на слотовете и графика, без да закачаме истинските business и CAS.

## Направено
- `BookingHttpCharacterizationTest` вдига booking с Testcontainers Postgres и Redis.
- Business и CAS са заменени с локален HTTP stub, за да се тества само booking.
- Понеделник 09:00–11:00, услуга 30 мин, един служител: 4 слота, първият започва 07:00Z (09:00 София).
- Клиент без часове получава `view` CLIENT и празен списък салони.
- График без `X-User-Id` е 401 `UNAUTHORIZED`.

## Как се тества
```bash
mvn -q -Dtest=BookingHttpCharacterizationTest test
```
