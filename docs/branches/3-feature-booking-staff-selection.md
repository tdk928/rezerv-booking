# feature/booking-staff-selection

## Цел
Клиентът да вижда кои конкретни служители са свободни за избрания слот и
резервацията винаги да е за точно един изрично избран служител.

## Направено
- Public slots вече връщат `staff[]` с `{ id, displayName }` за всеки час,
  като съществуващото `staffIds[]` се запазва за съвместимост.
- `staffId` в `CreateAppointmentRequest` е задължителен (`@NotNull`).
- Премахнат е random изборът на служител.
- Service validation връща `STAFF_REQUIRED`, ако няма избор, и
  `STAFF_UNAVAILABLE`, ако избраният служител вече не е свободен.
- Postman create request включва `staffId`.
- Добавени unit тестове за имената в slot response, задължителния избор и
  записването при избрания служител.

## Решения
- Няма нов endpoint: availability контекстът от `rezerv-business` вече съдържа
  `displayName`, график и услуги за служителя.
- Backend валидира избора повторно след Redis lock, както и досега.

## Как се тества
```bash
./mvnw -q test
```

Ръчно: извикай slots, избери `staff[].id` от конкретния слот и го подай като
`staffId` към `POST /bookings/appointments`.
