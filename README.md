# Price Tracker

Сервис получает среднюю цену торговой пары Binance (`GET /api/v3/avgPrice`) по расписанию,
сохраняет её в PostgreSQL и отдаёт через REST API.

Проект разделён на два независимых сервиса:

- **`scheduler`** — опрашивает Binance по расписанию, применяет rate limit / retry / circuit breaker и сохраняет цены в БД;
- **`info`** — read-only REST API для получения последней цены, средней, страницы записей и тренда.

Оба сервиса самостоятельные Maven-проекты. В корне находится только агрегирующий `pom.xml`
для удобной сборки `./mvnw test` из корня.

## Содержание

- [Архитектура](#архитектура)
- [Стек](#стек)
- [REST API](#rest-api)
- [Обработка ошибок Binance и rate limits](#обработка-ошибок-binance-и-rate-limits)
- [Метрики](#метрики)
- [Логи](#логи)
- [Kubernetes](#kubernetes)
- [Алертинг](#алертинг)
- [Docker-образы](#docker-образы)
- [Запуск через Docker Compose](#запуск-через-docker-compose)
- [Локальный запуск и тесты](#локальный-запуск-и-тесты)
- [Переменные окружения](#переменные-окружения)
- [Структура проекта](#структура-проекта)
- [Ограничения и заметки](#ограничения-и-заметки)

## Архитектура

```mermaid
flowchart LR
    User["Пользователь / API-клиент"] --> Gateway["Envoy Gateway<br/>Gateway API, HTTPRoute /api"]
    Gateway --> Info["info<br/>REST API, 2 реплики"]
    Info --> PG[("PostgreSQL 16<br/>prices")]
    Scheduler["scheduler<br/>опрос Binance, 1 реплика"] --> PG
    Scheduler --> Binance["Binance API<br/>avgPrice"]
    Migrations["Liquibase Job"] --> PG

    subgraph OBS["Observability"]
        VM["VictoriaMetrics"]
        VMA["vmalert + Alertmanager"] --> TG["Telegram"]
        Vector["Vector"] --> VL["VictoriaLogs"]
    end

    VM -.->|"метрики"| Info
    VM -.->|"метрики"| Scheduler
    VM -.->|"метрики"| PG
    Info -.->|"ECS-логи"| Vector
    Scheduler -.->|"ECS-логи"| Vector
    VMA --> VM
```

Поток данных:

1. `scheduler` по `@Scheduled(fixedDelay = BINANCE_POLL_INTERVAL)` запрашивает `avgPrice` у Binance.
2. Ответ маппится MapStruct-маппером в `PriceEntity` и сохраняется в таблицу `prices`:
   - `symbol` — торговая пара;
   - `price` — `BigDecimal` (`NUMERIC(38, 18)`);
   - `fetched_at` — `TIMESTAMP WITH TIME ZONE`, значение из `closeTime` ответа Binance (epoch millis → `Instant`).
3. `info` читает `prices` и отдаёт данные через REST. Запись и чтение идут через одну БД, напрямую сервисы не общаются.

## Стек

| Компонент | Технологии |
|---|---|
| Язык и сборка | Java 21, Maven (`./mvnw`), Spring Boot 3.5.16 |
| Сервисы | `info`, `scheduler` (независимые модули) |
| БД и миграции | PostgreSQL 16, Liquibase 4.31 (formatted SQL, `migrations/`) |
| ORM / маппинг | Spring Data JPA, MapStruct 1.6.3, Lombok |
| Устойчивость | Resilience4j 2.4.0 (`@Retry`, `@CircuitBreaker`, fallback) |
| Метрики | Spring Boot Actuator, Micrometer, Prometheus registry |
| Тесты | JUnit 5, AssertJ, Mockito, Testcontainers (PostgreSQL 16), WireMock 3 |
| Инфраструктура | Docker (multi-stage), Docker Compose, Kubernetes (minikube), Helm |
| Observability | VictoriaMetrics, VictoriaLogs + Vector, vmalert, Alertmanager |
| Качество кода | Spotless (Palantir Java Format), `.editorconfig` |

## REST API

Базовый путь: `/api/v1/prices`. Даты в запросах — ISO-8601 с offset/UTC
(`2026-12-30T12:00:00Z` или `2026-12-30T15:00:00+03:00`), нормализуются к UTC.
Интервал `[from, to]` включительный. В ответах `price` и `averagePrice` — JSON-числа на базе `BigDecimal`
(без `double`), `fetchedAt` — строка в UTC `YYYY-MM-DDTHH:mm:ssZ`.

### 1. Последняя сохранённая цена

```http
GET /api/v1/prices/latest
```

```json
{
  "symbol": "BNBUSDT",
  "price": 456.37939969,
  "fetchedAt": "2026-12-30T18:38:49Z"
}
```

Если записей ещё нет — `404 Not Found`.

### 2. Средняя цена за период

```http
GET /api/v1/prices/average?from=2026-12-30T00:00:00Z&to=2026-12-31T00:00:00Z
```

```json
{
  "averagePrice": 456.3784345238462
}
```

Считается в PostgreSQL функцией `AVG(price)` по строкам `symbol` в `[from, to]`.
Если записей за период нет — `404 Not Found`.

### 3. Записи за период с пагинацией

```http
GET /api/v1/prices?from=2026-12-30T18:30:00Z&to=2026-12-30T18:45:00Z&page=0&size=20
```

```json
{
  "items": [
    {
      "symbol": "BNBUSDT",
      "price": 456.37939969,
      "fetchedAt": "2026-12-30T18:38:49Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 13,
  "hasNext": true
}
```

- сортировка по `fetchedAt` по убыванию (сначала новые);
- `page` по умолчанию `0` (`>= 0`), `size` по умолчанию `20` (`>= 1`);
- пустой диапазон возвращает `200` с `items: []`, `totalElements: 0`, `hasNext: false`.

### 4. Тренд за период

```http
GET /api/v1/prices/trend?from=2026-12-30T00:00:00Z&to=2026-12-31T00:00:00Z
```

```json
{
  "symbol": "BNBUSDT",
  "start_date": "2026-12-30",
  "end_date": "2026-12-31",
  "trend": "UPWARD"
}
```

Правило расчёта: сравниваются первая и последняя цена в диапазоне (упорядоченные по `fetchedAt`):

- последняя больше первой → `UPWARD`;
- последняя меньше первой → `DOWNWARD`;
- равны или в диапазоне одна запись → `FLAT`.

`start_date`/`end_date` — даты UTC в формате `YYYY-MM-DD` (из `from`/`to`).
Если записей нет — `404 Not Found`.

### Ошибки

Ошибки возвращаются в формате `ProblemDetail` (RFC 9457):

- `400` — невалидные параметры (`from > to`, отсутствует `from`/`to`, неверный формат даты, `page < 0`, `size < 1`, `ConstraintViolationException`);
  для ошибок валидации добавляется поле `errors` вида `{ "поле": "сообщение" }`;
- `404` — нет данных для символа/диапазона;
- `500` — необработанная ошибка, логируется с HTTP-методом, URI и причиной.

## Обработка ошибок Binance и rate limits

В `scheduler`:

- **Rate limiter (`BinanceRateLimiter`)** — локальная блокировка в памяти на `AtomicReference<Instant>`:
  - при `429`/`418` парсит `Retry-After` в секундах (`RetryAfterParser`, бин с `@Slf4j`), при отсутствии/невалидности заголовка —
    fallback `60s`; невалидный/отрицательный заголовок логируется `WARN` с `action="parse Retry-After"`, `retryAfter`;
  - выставляет `blockedUntil = now + delay` (не сокращает уже существующую блокировку);
  - пока `now < blockedUntil`, шедуллер **пропускает тики** (лог `action="skip price fetch"`, `blockedUntil`) и не ходит в Binance;
  - `429/418` не ретраятся и не считаются ошибкой circuit breaker — они доходят до обработчика rate limit.
- **Retry (`BinancePriceFetcher`, Resilience4j)** — до 3 попыток с паузой 1с только для `ResourceAccessException`
  (таймауты/сеть) и `HttpServerErrorException` (5xx).
- **Circuit breaker (`BinancePriceGateway`, Resilience4j)** — окно 10 вызовов, минимум 5 вызовов, порог ошибок 50%,
  открытое состояние 30с, 2 пробных вызова в half-open; `HttpClientErrorException` (4xx) игнорируется breaker'ом.
- **Fallback (`BinancePriceGateway.fetchFallback`)** — при исчерпании ретраев или открытом breaker пишет `WARN`
  (`action="binance fallback"`, `symbol`, причина) и возвращает `Optional.empty()`: тик пропускается, в БД ничего
  не пишется, шедуллер продолжает работать.
- **Ошибки сохранения** (например, нарушение `UNIQUE (symbol, fetched_at)` при гонке) логируются `ERROR`,
  не пробрасываются наружу.
- Защита от дублей на уровне БД: `UNIQUE (symbol, fetched_at)`, `CHECK (price > 0)`, `NOT NULL`.

## Метрики

Оба сервиса экспортируют метрики Prometheus на отдельных management-портах:

- `info` — `:8082/actuator/prometheus` (`INFO_METRICS_PORT`);
- `scheduler` — `:8083/actuator/prometheus` (`SCHEDULER_METRICS_PORT`);
- `postgres-exporter` — `:9187/metrics` (sidecar в поде PostgreSQL).

Также доступны `/actuator/health`, `/actuator/health/readiness`, `/actuator/health/liveness`.

### Бизнес-метрики

| Метрика (Prometheus) | Тип | Теги | Где и когда |
|---|---|---|---|
| `price_fetch_total` | Counter | `symbol`, `result=success\|fallback\|rate_limited\|skipped\|error` | `PriceServiceImpl`: исходы опроса Binance |
| `price_fetch_duration_seconds_count/_sum/_bucket` | Timer | `symbol`, `result` | время вызова `BinancePriceGateway` (с ретраями) |
| `price_save_total` | Counter | `symbol`, `result=success\|failure` | результат сохранения `PriceRepository.save` |
| `price_rate_limit_active` | Gauge 0/1 | — | `BinanceRateLimiter.isBlocked()` (1 — тики пропускаются) |
| `price_query_total` | Counter | `endpoint=latest\|average\|prices\|trend`, `result=success\|not_found\|invalid_range\|error` | `PriceQueryServiceImpl` |
| `price_latest_timestamp_seconds` | Gauge (epoch sec) | `symbol` | `fetchedAt` последней записи в БД, `0` если данных нет |

### Стандартные метрики

- HTTP: `http_server_requests_seconds_*` (с гистограммой для p95), коды, методы, `uri`, `outcome`;
- JVM/процесс: `jvm_memory_used_bytes`, `jvm_memory_max_bytes`, `jvm_gc_pause_seconds_*`, `jvm_threads_live_threads`, `process_cpu_usage`, `process_uptime_seconds`;
- HikariCP: `hikaricp_connections_active/idle/pending/max`, `hikaricp_connections_acquire_seconds_*`;
- Tomcat, Logback (`logback_events_total`);
- Resilience4j (scheduler): `resilience4j_circuitbreaker_state{name="binanceClient",state="closed|open|half_open"}`, `resilience4j_circuitbreaker_calls_seconds_*`, `resilience4j_circuitbreaker_failure_rate`, `resilience4j_retry_calls_total{kind=...}`;
- PostgreSQL: `pg_up`, `pg_stat_database_numbackends`, `pg_stat_database_xact_commit/rollback`, `pg_database_size_bytes`, `pg_locks_count`.

В Kubernetes метки `app` (`price-info`/`price-scheduler`/`price-postgres`), `pod`, `namespace` добавляются
через scrape-конфиг `kubernetes-pods` из VictoriaMetrics (по аннотациям `prometheus.io/*`), а тег
`application` — из конфигурации Micrometer.

Примеры PromQL:

```promql
sum by (result) (rate(price_fetch_total{app="price-scheduler"}[5m]))
sum by (endpoint, result) (rate(price_query_total{app="price-info"}[5m]))
histogram_quantile(0.95, sum by (le) (rate(price_fetch_duration_seconds_bucket{app="price-scheduler"}[5m])))
time() - max(price_latest_timestamp_seconds{app="price-info"})
```

## Логи

Оба сервиса пишут структурированные логи в **stdout в формате ECS JSON**:

```yaml
logging:
  structured:
    format:
      console: ecs
    ecs:
      service:
        name: price-info # или price-scheduler
        environment: ${ENVIRONMENT:local}
```

Пример записи `scheduler`:

```json
{
  "@timestamp": "2026-12-30T18:38:50.742148256Z",
  "log": {"level": "INFO", "logger": "com.mkhalez.pricetracker.services.implementation.PriceServiceImpl"},
  "service": {"name": "price-scheduler", "environment": "k8s", "version": "0.0.1-SNAPSHOT"},
  "message": "Saved price",
  "action": "save price",
  "symbol": "BNBUSDT",
  "price": 456.37939969,
  "fetchedAt": "2026-12-30T18:38:49.473Z",
  "ecs": {"version": "8.11"}
}
```

Ключевые события логируются через SLF4J key-value API (`action`, `symbol`, `price`, `fetchedAt`,
`from`, `to`, `page`, `size`, `totalElements`, `trend`, `status`, `blockedUntil`, `method`, `uri`).

В Kubernetes логи собирает **Vector DaemonSet** (Helm-чарт `victoria-logs-single`), парсит JSON в поле `log`,
фильтрует namespace `price-tracker` и контейнеры `info`/`scheduler`, и отправляет в **VictoriaLogs**.
Поля в VictoriaLogs: `log.action`, `log.price`, `log.fetchedAt`, `log.log.level`, `log.service.name`,
`kubernetes.pod_name`, `kubernetes.container_name` и др.

## Kubernetes

Манифесты лежат в `k8s/`, всё разворачивается в namespace **`price-tracker`** (observability-логи — в namespace `logging`).

### Приложение и БД

| Объект | Файл | Особенности |
|---|---|---|
| Namespace | `k8s/namespaces/price-tracker-namespace.yaml` | `price-tracker` |
| ConfigMap `price-info-config` | `k8s/configmaps/info-config.yaml` | `POSTGRES_*`, `BINANCE_SYMBOL`, `SERVER_PORT=8080`, `INFO_METRICS_PORT=8082`, `SPRING_LIQUIBASE_ENABLED=false` |
| ConfigMap `price-scheduler-config` | `k8s/configmaps/scheduler-config.yaml` | `POSTGRES_*`, `BINANCE_*` (`BINANCE_POLL_INTERVAL=PT30S`), `SCHEDULER_PORT=8081`, `SCHEDULER_METRICS_PORT=8083` |
| Secret `price-tracker-secrets` | `k8s/secrets/price-tracker-secrets.example.yaml` | пример с `change_me_*`; реальный файл в `.gitignore` |
| StatefulSet `price-postgres` + headless Service | `k8s/statefulsets/price-postgres-statefulset.yaml` | PostgreSQL 16, PVC 1Gi, `pg_isready` пробы, sidecar `postgres-exporter` :9187 |
| Job `price-tracker-migration` | `k8s/jobs/price-postgres-migration.yaml` | образ `mkhalez/price-tracker-migration:latest`, `wait-for-db` initContainer, Liquibase `update`, `backoffLimit: 3` |
| Deployment `price-info-deployment` | `k8s/deployments/info-deployment.yaml` | **2 реплики**, RollingUpdate `maxUnavailable: 0 / maxSurge: 1`, порты 8080/8082, пробы, ресурсы 100m/384Mi → 500m/768Mi, scrape-аннотации |
| Service `price-info` | `k8s/deployments/info-deployment.yaml` | ClusterIP, 80 → 8080 |
| Deployment `price-scheduler-deployment` | `k8s/deployments/scheduler-deployment.yaml` | **1 реплика**, стратегия **Recreate** (чтобы при rollout не работали два шедуллера одновременно), порты 8081/8083, пробы, ресурсы, scrape-аннотации |
| GatewayClass `eg` + Gateway `eg` | `k8s/gateway/00-gateway.yaml` | Gateway API (Envoy Gateway), HTTP-листенер на порту 80, `allowedRoutes.namespaces.from: Same` |
| HTTPRoute `price-info` | `k8s/gateway/10-httproute-info.yaml` | `parentRefs: [eg]`, path `/api` Prefix → Service `price-info:80` |
| Скрипт проверки | `k8s/gateway/gateway-traffic.sh` | port-forward Envoy Service и запросы к API через Gateway |

### Сетевые политики

- `00-default-deny-ingress.yaml` — запрет входящего трафика по умолчанию для всех подов namespace;
- `10-info-network-policy.yaml` — ingress от Envoy Gateway (`envoy-gateway-system`, поды Envoy proxy) на 8080 и от VictoriaMetrics на 8082; egress DNS и PostgreSQL:5432;
- `20-scheduler-network-policy.yaml` — ingress от VictoriaMetrics на 8083; egress DNS, PostgreSQL:5432 и интернет `0.0.0.0/0:443` (Binance);
- `30-postgres-network-policy.yaml` — ingress на 5432 от `info`, `scheduler`, migration Job; на 9187 от VictoriaMetrics; egress DNS;
- `40-migration-job-network-policy.yaml` — egress только DNS и PostgreSQL:5432;
- `50-vmsingle-network-policy.yaml` — ingress к VictoriaMetrics от vmalert;
- `60-alertmanager-network-policy.yaml` — ingress к Alertmanager от vmalert;
- `70-vmalert-network-policy.yaml` — egress vmalert к DNS, VictoriaMetrics и Alertmanager.

### Envoy Gateway (API gateway)

Точкой входа служит **Envoy Gateway** (Gateway API):

- `GatewayClass eg` с контроллером `gateway.envoyproxy.io/gatewayclass-controller`;
- `Gateway eg` в namespace `price-tracker` (HTTP-листенер :80);
- `HTTPRoute price-info` направляет запросы с path `/api` на Service `price-info:80`;
- Envoy создаёт свой Service в namespace `envoy-gateway-system` с меткой
  `gateway.envoyproxy.io/owning-gateway-name=eg`; проверка трафика идёт через него
  (port-forward, см. `k8s/gateway/gateway-traffic.sh`).

Установка Envoy Gateway:

```bash
helm upgrade --install eg oci://docker.io/envoyproxy/gateway-helm \
  -n envoy-gateway-system --create-namespace --wait --timeout 300s
kubectl apply -f k8s/gateway/00-gateway.yaml -f k8s/gateway/10-httproute-info.yaml
```

### Observability в Kubernetes

- **VictoriaMetrics**: Helm-чарт `vm/victoria-metrics-single` версии `0.49.0` (app `v1.154.0`), values — `k8s/metrics/guide-vmsingle-values.yaml`.
  Скрейпит поды по `prometheus.io/scrape=true`, `prometheus.io/port`, `prometheus.io/path` (job `kubernetes-pods`).
- **VictoriaLogs + Vector**: Helm-чарт `vm/victoria-logs-single`, values — `k8s/logging/victoria-logs-values.yaml`
  (retention 7d, PV 1Gi, Vector DaemonSet, фильтр по namespace `price-tracker` и контейнерам `info`/`scheduler`).
- **vmalert**: `k8s/alerting/vmalert-configmap.yaml`, `vmalert-deployment.yaml`, `vmalert-service.yaml`,
  правила — `k8s/alerting/alerts-configmap.yaml` (3 алерта).
- **Alertmanager**: Helm-чарт `prometheus-community/alertmanager`, values — `k8s/alerting/alertmanager-values.yaml`;
  токен Telegram-бота монтируется из Secret `alertmanager-telegram` (шаблон — `k8s/alerting/alertmanager-telegram-secret.example.yaml`).

## Алертинг

В vmalert загружены **3 основных алерта** (группа `price-tracker`, evaluation interval 30s):

| Алерт | Severity | For | Формула | Что проверяет |
|---|---|---|---|---|
| `PriceInfoHighErrorRate` | critical | 5m | доля `http_server_requests_seconds_count{app="price-info",outcome="SERVER_ERROR",uri!~"/actuator.*"}` / все запросы `> 0.05` при трафике `> 0.2 rps` | доля 5xx у `info` больше 5% |
| `PriceDataStale` | critical | 2m | `time() - (max(price_latest_timestamp_seconds{app="price-info"}) or vector(0)) > 180` | последняя цена в БД старше 180с (6 интервалов опроса) |
| `PostgresDown` | critical | 1m | `max(pg_up{app="price-postgres"}) == 0 or absent(pg_up{app="price-postgres"})` | PostgreSQL недоступен или пропал exporter |

Alertmanager (`k8s/alerting/alertmanager-values.yaml`):

- receiver `telegram`, `group_by: [alertname, service]`, `group_wait: 10s`, `group_interval: 1m`, `repeat_interval: 2h`;
- маршруты: `severity="critical"` → `repeat_interval: 30m`, `severity="warning"` → `4h`;
- `send_resolved: true`, HTML-шаблон с alertname, severity, pod, summary, description;
- токен бота — в Secret `alertmanager-telegram` (файл `/etc/alertmanager/secrets/telegram-token`),
  `chat_id` — в `alertmanager-values.yaml` (сейчас там placeholder `123456789`, замени на свой).

## Docker-образы

Оба сервиса собираются multi-stage Dockerfile'ами (builder на `maven:3.9-eclipse-temurin-21`,
runtime на `eclipse-temurin:21-jre-alpine`, Maven-зависимости кешируются BuildKit cache-mount в `/root/.m2`):

- `info/Dockerfile` → `mkhalez/price-tracker-info:latest`;
- `scheduler/Dockerfile` → `mkhalez/price-tracker-scheduler:latest`;
- `migrations/Dockerfile` → `mkhalez/price-tracker-migration:latest` (`liquibase/liquibase:4.29` + changelog).

В runtime-образы приложений также копируется папка `migrations/`, поэтому приложение может само применить
миграции при локальном запуске; в Compose и Kubernetes Liquibase вынесен в отдельный контейнер/Job,
а у приложений выставлено `SPRING_LIQUIBASE_ENABLED=false`.

Сборка и пуш:

```bash
docker build -t mkhalez/price-tracker-info:latest -f info/Dockerfile .
docker build -t mkhalez/price-tracker-scheduler:latest -f scheduler/Dockerfile .
docker build -t mkhalez/price-tracker-migration:latest -f migrations/Dockerfile migrations

docker push mkhalez/price-tracker-info:latest
docker push mkhalez/price-tracker-scheduler:latest
docker push mkhalez/price-tracker-migration:latest
```

Для minikube образы можно не тянуть из registry, а загрузить локально:

```bash
minikube image load mkhalez/price-tracker-info:latest
minikube image load mkhalez/price-tracker-scheduler:latest
minikube image load mkhalez/price-tracker-migration:latest
```

## Запуск через Docker Compose

```bash
cp .env.example .env   # опционально: можно не копировать, в compose есть значения по умолчанию
docker compose up -d --build
docker compose ps
```

Состав: `postgres` → `liquibase` (одноразовый, накатывает `migrations/`) → `scheduler` и `info`.
Первый опрос Binance выполняется через `BINANCE_POLL_INTERVAL` (по умолчанию 30 секунд),
поэтому `latest` до первого опроса вернёт `404`.

Проверка:

```bash
curl http://localhost:8080/api/v1/prices/latest
curl "http://localhost:8080/api/v1/prices/average?from=2026-12-30T00:00:00Z&to=2026-12-31T00:00:00Z"
curl "http://localhost:8080/api/v1/prices?from=2026-12-30T00:00:00Z&to=2026-12-31T00:00:00Z&page=0&size=20"
curl "http://localhost:8080/api/v1/prices/trend?from=2026-12-30T00:00:00Z&to=2026-12-31T00:00:00Z"

curl http://localhost:8082/actuator/prometheus   # метрики info
curl http://localhost:8083/actuator/prometheus   # метрики scheduler
```

Чтобы быстрее увидеть данные:

```bash
BINANCE_POLL_INTERVAL=PT5S docker compose up -d --build
```

Остановка: `docker compose down` (с удалением данных БД — `docker compose down -v`).

## Локальный запуск и тесты

Требования: Java 21, Maven (или `./mvnw`), PostgreSQL 16 (для интеграционных тестов — Docker).

Тесты и форматирование:

```bash
./mvnw test              # все тесты (unit + Testcontainers + WireMock)
./mvnw spotless:apply    # форматирование
./mvnw spotless:check    # проверка форматирования
```

В тестах используется Testcontainers PostgreSQL 16 и WireMock (эмуляция Binance); реальный Binance не вызывается,
шедуллер в тестах отключён через `app.binance.poll-interval=PT1H`.

Локальный запуск сервисов (нужен доступный PostgreSQL на `localhost:5432` с БД `price_tracker`):

```bash
export POSTGRES_HOST=localhost POSTGRES_PORT=5432 POSTGRES_DB=price_tracker
export POSTGRES_USER=price_tracker POSTGRES_PASSWORD=price_tracker

./mvnw -pl scheduler spring-boot:run
./mvnw -pl info spring-boot:run
```

При локальном запуске Liquibase включён и применит `migrations/changelog.xml` (рабочая директория
Maven-плагина настроена на корень проекта). В Docker Compose и Kubernetes миграции вынесены отдельно,
а у приложений `SPRING_LIQUIBASE_ENABLED=false`.

## Запуск в Kubernetes (minikube)

Требования: `minikube`, `kubectl`, `helm`, Docker. Проверено на minikube v1.37 (docker driver, containerd).

```bash
minikube start --driver=docker --cpus=4 --memory=6144
```

### 1. Секреты, namespace, конфиги, БД

```bash
kubectl apply -f k8s/namespaces/price-tracker-namespace.yaml
kubectl apply -f k8s/configmaps/

cp k8s/secrets/price-tracker-secrets.example.yaml k8s/secrets/price-tracker-secrets.yaml
# при необходимости замени change_me* на свои значения
kubectl apply -f k8s/secrets/price-tracker-secrets.yaml

kubectl apply -f k8s/statefulsets/price-postgres-statefulset.yaml
kubectl rollout status statefulset/price-postgres -n price-tracker --timeout=240s
```

### 2. Образы и миграции

Образы собрать и запушить (см. раздел «Docker-образы») или загрузить в minikube через `minikube image load`.
Затем:

```bash
kubectl apply -f k8s/jobs/price-postgres-migration.yaml
kubectl wait --for=condition=complete job/price-tracker-migration -n price-tracker --timeout=180s
```

### 3. Приложение, сетевые политики и Envoy Gateway

```bash
kubectl apply -f k8s/deployments/ -f k8s/networkpolicies/
kubectl rollout status deployment/price-info-deployment -n price-tracker --timeout=240s
kubectl rollout status deployment/price-scheduler-deployment -n price-tracker --timeout=240s

# Envoy Gateway (Gateway API)
helm upgrade --install eg oci://docker.io/envoyproxy/gateway-helm \
  -n envoy-gateway-system --create-namespace --wait --timeout 300s
kubectl apply -f k8s/gateway/00-gateway.yaml -f k8s/gateway/10-httproute-info.yaml
kubectl get gateway,httproute -n price-tracker
```

Проверка через Envoy Gateway (скрипт сам поднимает port-forward на Envoy Service):

```bash
./k8s/gateway/gateway-traffic.sh 5
```

Или вручную:

```bash
SVC=$(kubectl get svc -n envoy-gateway-system \
  -l gateway.envoyproxy.io/owning-gateway-name=eg \
  -o jsonpath='{.items[0].metadata.name}')
kubectl port-forward -n envoy-gateway-system "svc/$SVC" 8888:80
curl http://localhost:8888/api/v1/prices/latest
```

В minikube у Envoy Service внешний адрес может оставаться `pending` без `minikube tunnel`; для проверки используется port-forward, трафик через Gateway при этом работает.

### 4. Observability

```bash
helm repo add vm https://victoriametrics.github.io/helm-charts
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
helm repo update

# VictoriaMetrics
helm upgrade --install vmsingle vm/victoria-metrics-single --version 0.49.0 \
  -n price-tracker -f k8s/metrics/guide-vmsingle-values.yaml --wait --timeout 300s

# VictoriaLogs + Vector
helm upgrade --install victoria-logs vm/victoria-logs-single \
  -n logging --create-namespace -f k8s/logging/victoria-logs-values.yaml --wait --timeout 300s

# Alertmanager: секрет с реальным токеном Telegram
cp k8s/alerting/alertmanager-telegram-secret.example.yaml k8s/alerting/alertmanager-telegram-secret.yaml
# замени change_me_telegram_bot_token на реальный токен
kubectl apply -f k8s/alerting/alertmanager-telegram-secret.yaml
# и укажи свой chat_id в k8s/alerting/alertmanager-values.yaml
helm upgrade --install alertmanager prometheus-community/alertmanager \
  -n price-tracker -f k8s/alerting/alertmanager-values.yaml --wait --timeout 300s

# vmalert и правила алертов
kubectl apply -f k8s/alerting/vmalert-configmap.yaml \
  -f k8s/alerting/alerts-configmap.yaml \
  -f k8s/alerting/vmalert-deployment.yaml \
  -f k8s/alerting/vmalert-service.yaml
```

Проверка:

```bash
kubectl get pods -n price-tracker
kubectl get pods -n logging

# VictoriaMetrics UI/API
kubectl -n price-tracker port-forward svc/vmsingle-victoria-metrics-single-server 8428:8428
# http://localhost:8428/vmui/ и http://localhost:8428/targets

# vmalert (правила и состояние)
kubectl -n price-tracker port-forward svc/vmalert 8080:8080
# http://localhost:8080/api/v1/rules

# VictoriaLogs UI/API
kubectl -n logging port-forward svc/victoria-logs-victoria-logs-single-server 9428:9428
# http://localhost:9428/vmui/
```

## Переменные окружения

| Переменная | Где используется | По умолчанию | Описание |
|---|---|---|---|
| `POSTGRES_HOST` | info, scheduler, compose, k8s | `localhost` (`postgres` в compose, `price-postgres-service` в k8s) | хост PostgreSQL |
| `POSTGRES_PORT` | info, scheduler, compose, k8s | `5432` | порт PostgreSQL |
| `POSTGRES_DB` | info, scheduler, compose, k8s | `price_tracker` | имя БД |
| `POSTGRES_USER` | info, scheduler, compose, k8s | `price_tracker` | пользователь БД |
| `POSTGRES_PASSWORD` | info, scheduler, compose, k8s | `price_tracker` | пароль БД |
| `SERVER_PORT` | info | `8080` | HTTP-порт REST API |
| `INFO_METRICS_PORT` | info | `8082` | management-порт (health/prometheus) |
| `INFO_PORT` | docker compose | `8080` | публикуемый порт info на хосте |
| `SCHEDULER_PORT` | scheduler | `8081` | HTTP-порт приложения |
| `SCHEDULER_METRICS_PORT` | scheduler | `8083` | management-порт (health/prometheus) |
| `ENVIRONMENT` | info, scheduler | `local` (`k8s` в k8s) | поле `service.environment` в ECS-логах |
| `BINANCE_BASE_URL` | scheduler | `https://api.binance.com` | базовый URL Binance API |
| `BINANCE_SYMBOL` | info, scheduler | `BNBUSDT` | торговая пара |
| `BINANCE_POLL_INTERVAL` | scheduler | `PT30S` | интервал опроса, ISO-8601 (например `PT30S`, `PT1M`) |
| `BINANCE_CONNECT_TIMEOUT` | scheduler | `2000` | connect timeout, мс |
| `BINANCE_READ_TIMEOUT` | scheduler | `5000` | read timeout, мс |
| `SPRING_LIQUIBASE_ENABLED` | info, scheduler | `true` локально; `false` в compose/k8s | в compose/k8s миграции выполняет отдельный контейнер/Job |

## Структура проекта

```text
.
├── pom.xml                     # агрегатор модулей info + scheduler
├── docker-compose.yaml         # postgres + liquibase + scheduler + info
├── .env.example                # пример env для compose
├── migrations/                 # Liquibase (changelog.xml, create_tables/prices-table.sql, Dockerfile)
├── info/                       # сервис REST API (controllers, services, dto, mapper, exceptions, metrics)
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main, src/test
├── scheduler/                  # сервис опроса Binance (clients, resilience, rate limiter, scheduler, metrics)
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main, src/test
└── k8s/
    ├── namespaces/, configmaps/, secrets/, statefulsets/, jobs/, deployments/, gateway/
    ├── networkpolicies/
    ├── metrics/                # Helm values VictoriaMetrics
    ├── logging/                # Helm values VictoriaLogs + Vector
    └── alerting/               # vmalert, правила алертов, Alertmanager, example secret Telegram
```

## Ограничения и заметки

- **`scheduler` рассчитан на одну реплику**: `BinanceRateLimiter` хранит `blockedUntil` в памяти JVM,
  распределённой блокировки нет. В Kubernetes стоит `replicas: 1` и стратегия `Recreate`, чтобы при rollout
  не работали два шедуллера одновременно. Для горизонтального масштабирования шедуллера понадобится
  распределённая блокировка (например, ShedLock/PostgreSQL advisory lock) и общее состояние rate limit.
  `info`, наоборот, stateless и может масштабироваться (2 реплики в Deployment).
- `fetchedAt` берётся из `closeTime` ответа Binance (UTC), а не из локальных часов сервиса.
- В `Alertmanager` в репозитории лежит только example-секрет с фейковым токеном и placeholder `chat_id`;
  для реальных уведомлений в Telegram замените их на свои (реальные файлы секретов в `.gitignore`).
- В проекте нет Grafana: метрики смотрятся через VictoriaMetrics (`/vmui/`, PromQL API), логи — через VictoriaLogs (`/vmui/`),
  алерты — через vmalert/Alertmanager.
- Тестовое задание: сервис сбора средней цены Binance, PostgreSQL, Liquibase, REST API, unit/интеграционные тесты,
  Docker Compose, README.
