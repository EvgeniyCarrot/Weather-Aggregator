# Weather Aggregator

`Java 21` · `Spring Boot` · `Redis` · `Gradle` · `Docker Compose`

REST API возвращает текущую погоду по названию города. Приложение получает координаты через Open-Meteo, запрашивает погоду у Open-Meteo или OpenWeather и кэширует результаты в Redis. Клиент видит, кто предоставил данные, когда их измерили и насколько свежа запись в кэше.

[Быстрый старт](#быстрый-старт) · [REST API](#rest-api) · [Архитектура](#архитектура) · [Настройки](#настройки) · [Тесты](#тесты) · [Эксперименты](#эксперименты)

## Быстрый старт

Понадобятся **JDK 21**, **Docker с Compose** и доступ в интернет для первой сборки и запросов к поставщикам. Gradle запускается через Wrapper. Все команды выполняются из корня проекта.

> [!TIP]
> Для базового запуска достаточно Open-Meteo. Ключ OpenWeather понадобится только для резервного поставщика.

### 1. Запустите Redis и проверьте соединение

```bash
docker compose up -d redis
docker compose ps redis
docker compose exec -T redis redis-cli ping
```

Дождитесь ответа `PONG`. В локальной конфигурации Redis доступен по адресу `127.0.0.1:6379`.

### 2. Запустите приложение с одним погодным поставщиком

```bash
./gradlew bootRun --args='--app.openweather.enabled=false'
```

### 3. Во втором терминале проверьте приложение и запросите погоду

```bash
curl -fsS http://localhost:8080/actuator/health
curl -fsSG http://localhost:8080/api/v1/weather --data-urlencode 'city=Berlin'
```

Откройте [Swagger UI](http://localhost:8080/swagger-ui.html), выберите **Weather → GET /api/v1/weather → Try it out** и нажмите **Execute**. Спецификация доступна в формате [OpenAPI JSON](http://localhost:8080/v3/api-docs).

Чтобы завершить работу, нажмите `Ctrl+C` в терминале с Gradle, затем выполните `docker compose stop redis`.

## REST API

### `GET /api/v1/weather`

Обязательный query-параметр `city` принимает название города длиной от 2 до 100 символов. Для названий с пробелами и кириллицей используйте URL-кодирование.

```bash
curl -iG http://localhost:8080/api/v1/weather --data-urlencode 'city=New York'
```

При нескольких совпадениях сервис предпочитает точное название без учёта регистра. Если точного совпадения нет, он выбирает первый результат геокодирования. Для одноимённых городов проверяйте страну в ответе.

**Пример ответа HTTP 200**

```json
{
  "city": "Berlin",
  "country": "Germany",
  "temperature": 5.2,
  "feelsLike": 2.1,
  "humidity": 78,
  "windSpeed": 3.5,
  "provider": "OPEN_METEO",
  "observedAt": "2026-12-15T08:00:00Z",
  "cache": {
    "origin": "PROVIDER",
    "cached": false,
    "stale": false
  }
}
```

## Архитектура

Приложение работает как **модульный монолит**. Spring Boot запускает веб-слой, сервисы и интеграции в одном процессе. Redis работает отдельно. Каждый адаптер преобразует ответ внешнего API в общую модель `WeatherData`.

| Компонент | Ответственность |
|---|---|
| `WeatherApi`, `WeatherController` | HTTP-контракт, параметры запроса и передача результата клиенту |
| `GeocodingService` | Нормализация названия и выбор координат |
| `WeatherService` | Получение погоды для найденного города |
| `CacheAsideExecutor` | Чтение кэша, обновление и возврат доступных устаревших данных при сбое |
| `WeatherProviderResolver` | Последовательный вызов настроенных погодных поставщиков |
| `WeatherCircuitBreakerExecutor` | Независимый контроль отказов каждого погодного поставщика |
| `WeatherResponseMapper` | Преобразование результата в публичный DTO |

### Кэширование и отказоустойчивость

Приложение использует **Cache-Aside**. Геокодирование кэшируется по нормализованному названию, погода — по координатам. Для каждого вида данных действуют два срока хранения.

| Данные | Soft TTL | Hard TTL |
|---|---:|---:|
| Погода | 10 минут | 24 часа |
| Геокодирование | 24 часа | 7 суток |

**До Soft TTL** приложение использует запись сразу.

**После Soft TTL** оно пытается обновить данные и может вернуть старое значение при отказе поставщиков.

**После Hard TTL** Redis больше не отдаёт запись. Чтение устаревших данных не продлевает срок хранения.

### Отказ Redis и геокодирования

При отказе Redis приложение продолжает обращаться к поставщикам напрямую. Если доступ к Redis потерян, получить из него устаревшую копию тоже нельзя. Резервный OpenWeather предоставляет только погоду. Если Open-Meteo Geocoding недоступен и координат в кэше нет, запрос завершится с HTTP 503.

### Circuit Breaker

Circuit Breaker ведёт отдельную статистику для каждого погодного поставщика. В конфигурации проекта окно охватывает 10 вызовов. После первых 5 вызовов цепь открывается, если доля ошибок достигает 50%. В состоянии `OPEN` вызовы блокируются. Через 30 секунд следующий запрос может перевести цепь в `HALF_OPEN`, где разрешены 3 пробных вызова. Их результат определяет, возобновится ли обычная работа.

## Настройки

### Подключение OpenWeather

Получите ключ в личном кабинете OpenWeather. Для локального запуска в **zsh** введите его в скрытом приглашении. У приложения должно быть задано свойство `app.openweather.api-key` со значением `${OPENWEATHER_API_KEY:}`.

```zsh
read -rs 'OPENWEATHER_API_KEY?OpenWeather API key: '
echo
export OPENWEATHER_API_KEY
APP_OPENWEATHER_ENABLED=true ./gradlew bootRun
```

При включённом OpenWeather пустой ключ вызывает ошибку валидации конфигурации. После завершения работы и тестов удалите переменную из текущей оболочки командой `unset OPENWEATHER_API_KEY`.

## Тесты

Запустите Docker перед интеграционными тестами. Testcontainers создаёт отдельные контейнеры с динамическими портами. Для MockMvc запускать `bootRun` не требуется. Для условных тестов переменная окружения включает сценарий, а `--rerun-tasks` заставляет Gradle выполнить задачу повторно.

### Стандартная сборка

```bash
./gradlew clean build
```

Исполняемый JAR находится в `build/libs/`, отчёт JUnit — в `build/reports/tests/test/index.html`. Сборка без специальных флагов может пропустить условные тесты.

> [!IMPORTANT]
> Перед запуском `clean` сохраните нужные результаты предыдущих экспериментов вне `build/`.

### Отдельные группы

**Сервисы и выбор поставщика**

```bash
./gradlew test \
  --tests '*GeocodingServiceTest' \
  --tests '*WeatherServiceTest' \
  --tests '*WeatherProviderResolverTest'
```

**MVC, OpenAPI и конфигурация Swagger UI**

```bash
./gradlew test \
  --tests '*WeatherControllerTest' \
  --tests '*OpenApiIntegrationTest'
```

**Cache-Aside, резервный поставщик и Circuit Breaker**

```bash
./gradlew test \
  --tests '*CacheAsideIntegrationTest' \
  --tests '*WeatherFallbackCacheIntegrationTest' \
  --tests '*WeatherCircuitBreaker*Test'
```

**Истечение Hard TTL, таймаут Redis и восстановление**

```bash
RUN_REDIS_RESILIENCE_TESTS=true ./gradlew test \
  --tests '*RedisResilienceIntegrationTest' \
  --rerun-tasks
```

Для тестов с имитацией зависания Redis Docker должен поддерживать приостановку контейнера.

### Реальные погодные API

Эти команды требуют доступа в интернет. Для второй команды предварительно экспортируйте `OPENWEATHER_API_KEY`. Запросы к OpenWeather расходуют квоту аккаунта.

```bash
RUN_LIVE_API_TESTS=true ./gradlew test \
  --tests '*OpenMeteoLiveTest' \
  --rerun-tasks

RUN_OPENWEATHER_LIVE_TESTS=true ./gradlew test \
  --tests '*OpenWeatherLiveTest' \
  --tests '*OpenWeatherFallbackLiveTest' \
  --rerun-tasks
```

[↑ К началу](#weather-aggregator)