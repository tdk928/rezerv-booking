# feature/booking-slots

## Цел
Свободни слотове (30 мин), резервация с CLIENT JWT, Redis lock, статуси.

## Направено
- `GET /bookings/public/salons/{id}/slots?serviceId&from&to&staffId?`
- `POST /bookings/appointments` (CLIENT) — random staff ако липсва staffId
- `GET /bookings/appointments/mine`
- `POST .../complete|no-show|cancel` (owner или staff на обекта; cancel и от клиента)
- `SlotCalculator` — `[start, start+duration)` ⊆ свободен интервал; busy appointments + time_off
- BusinessClient → `/internal/salons/.../availability-context`
- Redis `lock:slot:<staffId>:<startsAt>` TTL 10s

## Как се тества
```bash
./mvnw -q test
```
Ръчно: добави staff + абонамент за услуга в business, после slots + create.
