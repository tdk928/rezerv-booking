# feature/required-args-constructor

## Цел
Конструкторите, които само записват `final` полета, да станат `@RequiredArgsConstructor`.

## Направено
- `ScheduleService`, `AvailabilityService`, `AppointmentService`, `SlotLockService`, двата controller-а.
- `CasClient` и `BusinessClient` остават с ръчен конструктор. Името на параметъра избира кой `RestClient` bean да влезе, а в booking има два.

## Как се тества
```bash
mvn -q test
```
