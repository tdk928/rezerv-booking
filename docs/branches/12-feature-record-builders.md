# feature/record-builders

## Цел
Часът и редът в графика да не се сглобяват с дълъг позиционен конструктор.

## Направено
- `@Builder` върху `AppointmentResponse` и `ScheduleItemResponse`.
- Всяко поле се подава с име.

## Как се тества
```bash
mvn -q test
```
