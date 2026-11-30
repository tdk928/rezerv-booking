# PROJECT LOG — rezerv-booking

Индекс на всички branches/PR-и (най-новите отгоре). Детайли за всеки branch:
`docs/branches/<branch-name>.md`.

| № | Branch | Дата | Обобщение |
|---|--------|------|-----------|
| 14 | feature/appointment-reviews | 2026-11-30 | Оценка само за приключен час, веднъж, без редакция. Колега от същата фирма не може. |
| 13 | feature/step-logs | 2026-11-30 | Графикът, слотовете и запазването логват всяка стъпка. |
| 12 | feature/record-builders | 2026-11-30 | Големите response record-и се пълнят с `@Builder`. |
| 11 | feature/separate-swagger-ui | 2026-11-30 | Swagger само за booking на `/index.html`. |
| 10 | feature/readable-services-and-openapi | 2026-11-30 | Слотовете и запазването са на стъпки. Всеки endpoint е в OpenAPI. |
| 9 | feature/service-logs | 2026-11-30 | Логове за запазване, слотове, график и всяка заявка. |
| 8 | feature/schedule-parallel-lookups | 2026-11-30 | Графикът взима етикетите от business и имената от CAS на два virtual thread-а. |
| 7 | feature/required-args-constructor | 2026-11-30 | `@RequiredArgsConstructor` за сървизите и контролерите. Двата RestClient клиента остават ръчни. |
| 6 | feature/modern-junit-suite | 2026-11-30 | Interview примери за правилата и integration на запазване на час: ред в PostgreSQL, Redis lock, 409 при повторен слот, график по роля. |
| 5 | feature/characterization-contracts | 2026-11-30 | HTTP characterization на слотове (4 слота, 07:00Z) и график (CLIENT празен, 401 без header). |
| 4 | feature/appointment-schedule | 2026-11-30 | `GET /bookings/schedule`: предстоящи и минали часове за клиент (само неговите), служител (само неговите клиенти) и собственик (всички в обектите му, по обект). |
| 3 | feature/booking-staff-selection | 2026-08-06 | Slots връщат свободни служители с имена; `POST /appointments` изисква точно един `staffId` и вече няма random assignment. |
| 2 | feature/booking-slots | 2026-07-19 | Публични слотове 30 мин, `POST /appointments` (CLIENT, random staff), Redis lock, complete/no-show/cancel. Чете business `/internal/availability-context`. |
| 1 | feature/booking-skeleton | 2026-07-19 | Spring Boot 3.5.16 скелет на :8083 — Java 21, JPA+Flyway (`booking_db`), Redis, виртуални threads, appointments/reviews schema (V1), статуси BOOKED→COMPLETED/NO_SHOW/CANCELLED, BookingHorizon (днес…+1 месец), context headers, error формат, Postman, unit + Testcontainers тестове. Още няма публични booking ендпойнти. |
