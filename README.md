# Price Tracker

Сервис по расписанию получает среднюю цену торговой пары Binance
(`GET https://api.binance.com/api/v3/avgPrice`), сохраняет её в PostgreSQL и отдаёт через REST API.

## Стек

- Java 21, Spring Boot 3.5
- Maven
- PostgreSQL и Liquibase — в следующих изменениях
- Docker Compose, observability и Kubernetes — в следующих изменениях

## Статус

Сейчас в репозитории только каркас проекта без бизнес-логики и миграций.

## Запуск

```bash
./mvnw spring-boot:run
```

Проверка:

```bash
./mvnw test
```
