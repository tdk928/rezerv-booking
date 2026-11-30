# feature/schedule-parallel-lookups

## Цел
Имената за графика да се вземат от business и CAS едновременно.

## Направено
- `ScheduleService.loadCatalog` пуска `fetchScheduleLabels` и `lookupUsers` през `newVirtualThreadPerTaskExecutor`.
- Двете викания не зависят едно от друго и не пипат Hibernate сесията.
- Ако business върне грешка, тя излиза както досега. CAS при грешка пак връща празен списък и името остава „Клиент“.

## Как се тества
```bash
mvn -q -Dtest=ScheduleServiceTest,BookingFlowIntegrationTest test
```
