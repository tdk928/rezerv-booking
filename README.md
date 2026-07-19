# rezerv-booking

Микросервиз от платформата **REZERV** (онлайн резервации за салони за красота /
бръснарници в България). Отговаря за: свободни слотове, резервации с Redis lock,
статуси + история, verified отзиви.

- **Порт:** 8083
- **Стек:** Java 21, Spring Boot 3.x (MVC, virtual threads), Maven, PostgreSQL (`booking_db`), Flyway, Redis
- **Достъп:** само през `rezerv-gateway` (:8080) — `/api/bookings/**`; публични слотове `/api/bookings/public/**`
- **Зависимост:** чете графици/служители от `rezerv-business` през `/internal/**`

## Стартиране (dev)

Предусловие: Postgres (`booking_db` на :5433) + Redis (:6380) от `~/Desktop/rezerv/infra`.

```bash
./mvnw spring-boot:run
curl http://localhost:8083/actuator/health
```

## Git workflow

`feature/* → development → test → main`

История: [docs/PROJECT_LOG.md](docs/PROJECT_LOG.md)

## Postman

Колекция: [postman/rezerv-booking.postman_collection.json](postman/rezerv-booking.postman_collection.json)
