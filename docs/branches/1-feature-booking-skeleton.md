# feature/booking-skeleton

## Цел
Базов Spring Boot скелет на `rezerv-booking` (:8083) с база, Redis и конвенциите
на останалите REZERV backend сервизи — основа за слотове и резервации.

## Направено
- Git: `main` / `test` / `development` + branch `feature/booking-skeleton` от `development`.
- `pom.xml` — Spring Boot **3.5.16**, Java **21**, Maven wrapper:
  web, validation, actuator, JPA, Flyway, Redis, Lombok, Testcontainers.
- `application.yml` — порт **8083**, `booking_db` (:5433), Redis (:6380),
  virtual threads, `rezerv.timezone=Europe/Sofia`, `rezerv.business.base-url`.
- Flyway **V1**: `appointments`, `appointment_status_history`, `reviews`
  (статуси: `BOOKED`, `COMPLETED`, `NO_SHOW`, `CANCELLED`).
- JPA entities (Lombok) за трите таблици; `AppointmentStatus` enum.
- Gateway context: `ContextHeaders`, `ContextHeaderFilter`, `RequestContext.requireClient()`.
- Единен `@RestControllerAdvice` → `ErrorResponse`.
- `BookingHorizon` — резервации от днес до същата дата +1 месец включително.
- `AppointmentStatusTransitions` — разрешени преходи от `BOOKED`.
- Postman колекция (health).
- Тестове: unit (horizon, transitions, RequestContext) + `contextLoads` с Testcontainers
  (Postgres + Redis).

## Решения
- Слотове/create appointment API **не** са в този branch — следващи feature branches
  след staff/графици в business.
- Redis е включен от ден 1 (за бъдещ `lock:slot:<staffId>:<startsAt>`), без lock логика още.
- Статус при създаване ще е `BOOKED`; staff/owner маркира `COMPLETED` или `NO_SHOW`;
  `CANCELLED` преди посещението.
- Без JWT валидация в сервиза — вярва на gateway headers (като business/cas).

## Как се тества
```bash
./mvnw -q test
./mvnw spring-boot:run
curl http://localhost:8083/actuator/health
```

## За frontend-а
Още няма booking ендпойнти през gateway. Наличен е само
`GET /actuator/health` директно на :8083.
Gateway вече маршрутизира `/api/bookings/**` → :8083 (празно засега).
