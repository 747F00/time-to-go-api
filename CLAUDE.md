# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

`time-to-go` is a Spring Boot (Kotlin) REST backend that answers "when should I leave?".
Given a start place, an end place, a target arrival time, and a transportation mode, it
computes the latest departure time and the route. It has **no database** — all data is
fetched live from two official APIs: **Kakao Local** (place-name → coordinates) and
**ODsay** (public-transit routing, quota ~1,000 calls/day). Only **public transit** is
supported; the codebase previously scraped Naver Map's undocumented web APIs (see git
history) but was migrated off them.

## Build, run, test

```bash
./gradlew bootRun          # Run the server (needs src/main/resources/application.yml — see below)
./gradlew build            # Compile + test + ktlint
./gradlew build -x test    # Compile only (used by the Dockerfile)
./gradlew test             # Run all tests (JUnit 5)
./gradlew test --tests "org.f00.timetogo.TimeToGoApplicationTests"   # Single test class
./gradlew ktlintCheck      # Lint
./gradlew ktlintFormat     # Auto-fix lint
```

- JDK 17, Kotlin 1.9.23, Spring Boot 3.2.4, Spring MVC (`spring-boot-starter-web`).
- The Kotlin 1.9.23 Gradle plugin **cannot run under JDK 25+** (it aborts with a bare
  `25.0.2`-style version error before compiling). Build with JDK 17–21:
  `JAVA_HOME=<jdk17-21> ./gradlew …`.
- REST endpoints (default port 8080):
  - `GET /places?placeName=&long=&lat=` → `[Place]` (`long`/`lat` optional).
  - `GET /departure-time?...` → `Path` using lower_case query params:
    `departure_longitude`, `departure_latitude`, `departure_id`, `departure_name`,
    `departure_address`, `arrival_longitude`, `arrival_latitude`, `arrival_id`,
    `arrival_name`, `arrival_address`, `arrival_time`, and `transportation`.
  - `POST /journeys` → `JourneyResponse` (201). JSON body: `departure`/`destination`
    (each `{longitude, latitude, id, name, address}`), `arrivalDeadline`, `deviceId`,
    `deviceToken`, `destinationBufferMinutes`, `firstFloorEgressMinutes`,
    `notificationLeadTimeMinutes`, `arrivalNotificationThresholdMinutes`. One living
    journey per `deviceId` — a second create while one is `ACTIVE` returns **409**
    (checked before any ODsay call, to protect quota). The response deliberately omits
    `deviceToken` (a credential), `lastPolledAt` and `departureAlertSent` (internal
    scheduler bookkeeping) — see `journey/JourneyResponse.kt`.
  - `DELETE /journeys/{id}` → 204. Sets `MonitoringState.CANCELLED` (does not delete the
    record) and frees the device to create a new journey. Idempotent for unknown ids.

### Required local config (gitignored)

`application.yml` is **not** committed — both `src/main/resources/*.yml` and the repo-root
`/application.yml` are gitignored. CI/CD inject the file from the `APPLICATION` secret, so
the repo ships **no** config; you must supply your own. Spring loads a root `./application.yml`
(if present) at higher precedence than the classpath copy. Required keys (see
`config/*Properties.kt`, bound via `lateinit` — startup fails if missing):
- `app.kakao.apikey` — Kakao REST API key (sent as the `Authorization: KakaoAK …` header)
- `app.odsay.apikey` — ODsay API key (URL-encoded into the query string at call time)
- `spring.cors.allowed-origins` — list (or `*`); consumed by `config/CorsProperties` +
  `config/WebConfig`, applied to `/**`. Endpoint URLs are **constants** in the services
  (`KAKAO_SEARCH_URL`, `OdsayService.PATH_SEARCH_URL`), not config.

For local runs, keys live in the gitignored `.env`; the committed template uses
`${KAKAO_API_KEY:}` / `${ODSAY_API_KEY:}` / `${CORS_ALLOWED_ORIGINS:*}` placeholders, so
`set -a; source ./.env; set +a` before `./gradlew bootRun`.

Note: `DataSourceAutoConfiguration` is excluded in `application.yml` — JPA is on the
classpath but no datasource is configured; do not assume a persistence layer exists.

### Local dev container

For anyone developing against this API without running Gradle directly
(e.g. `time-to-go-web`'s dev environment), `docker-compose.dev.yml` runs
the API in a container fully isolated from production:

```bash
# one-time: ensure src/main/resources/application.yml exists
# (cp application.yml.example src/main/resources/application.yml if not)

docker compose -f docker-compose.dev.yml up --build
```

API is then live at `http://localhost:8081` — a different port from
production's 8080 on this same host. Rebuild (`--build`) whenever backend
source changes; this container has no hot reload, it's a stable target
for other apps to develop against, not an API iteration tool (use
`./gradlew bootRun` for that).

## Architecture

REST controllers → service layer calling Kakao + ODsay → typed JSON results.

- **`place/PlaceController`** (`GET /places`) and **`navigator/NavigatorController`**
  (`GET /departure-time`) — the two `@RestController` entry points. The departure-time
  request uses flattened lower_case query params (`departure_*`, `arrival_*`, `arrival_time`,
  `transportation`); `PlaceConverter` maps those `PlaceInput` values → `Place`. Coordinate
  query params are optional, and missing coordinates are resolved by place name.
- **`place/PlaceService`** — resolves a free-text place name (+ optional lon/lat bias) to a
  concrete `Place` (id, coords, address) via the **Kakao Local** keyword-search REST API,
  parsing the `documents[]` JSON with **Gson**. (Kakao `x` = longitude, `y` = latitude.)
- **`navigator/NavigatorService`** — orchestrator, transit-only. `getDeparturePath` makes a
  **single** ODsay call and computes `departureTime = arrivalTime − totalTime` (ODsay returns
  a static trip time, so there is **no** iterative search and no time-of-day/last-train
  awareness). Coordinates already on the incoming `Place` are reused; Kakao is only re-queried
  when a coordinate is missing. Non-`PUBTRANS` modes throw `CustomException`.
- **`navigator/OdsayService`** — the ODsay client. One `searchPubTransPathT` call returns both
  the total time and the `subPath[]` breakdown, parsed with **kotlinx.serialization**
  (`Json.parseToJsonElement`) into `Route`/`Vehicle`. ODsay times are minutes; the service
  converts to **seconds** to match the previous response contract.
- **`navigator/TransitColors`** — ODsay supplies no line colors (Naver did), so this maps the
  ODsay subway `subwayCode` / bus `type` to best-effort hex for `Vehicle.color`/`darkColor`;
  unknown codes fall back to gray.

> Removed in the migration: `MapService<T>`, `PubtransService`, `BikeService`,
> `ArrivalTimeResult`, and the iterative-search loop. `Transportation` still has
> `BIKE`/`CAR`/`WALK` for request compatibility but only `PUBTRANS` is implemented.

### External-API conventions (important)

- **CORS** is applied in `config/WebConfig` (a `WebMvcConfigurer`) from
  `spring.cors.allowed-origins`; `*`/empty uses `allowedOriginPatterns("*")`, otherwise an
  explicit allow-list. A 403 "Invalid CORS request" means the request's `Origin` isn't allowed.
- Kakao auth is the `Authorization: KakaoAK <key>` header; the ODsay key is URL-encoded into
  the query string. ODsay error responses carry an `error` object instead of `result`.
- Both APIs are documented/official, but still wrap parsing in try/catch and rethrow
  `CustomException` — a place with no `documents`, or an ODsay `error`/empty `path`, should
  surface as a clean 400.

### Error handling

- Throw `CustomException(message)` (a plain `RuntimeException` in `exception/`) for any
  user-facing failure; the Korean message is shown to the client.
- `exception/GlobalExceptionHandler` (a `@RestControllerAdvice`) maps `CustomException` to
  **HTTP 400** with an `ErrorResponse` body (`{"message": ...}`).

## Conventions

- ktlint enforced in CI (gate on `./gradlew build`). `.editorconfig` **allows wildcard
  imports** (`no-wildcard-imports` disabled) — don't "fix" them.
- Package root is `org.f00.timetogo` (the natural `org.747f00.time-to-go` is an invalid
  Java identifier — see `HELP.md`).
- **Time is Seoul, never the host.** Every `LocalDateTime` crossing the API is zone-less
  and written by a Korean client, and the journey scheduler compares those values against
  "now" — so `config/ClockConfig` pins `Clock.system(Asia/Seoul)`. The production container
  (`eclipse-temurin:*-alpine`, no `TZ` set) runs in **UTC**, so a host-derived clock would
  judge deadlines and fire departure alerts 9 hours out. Inject `Clock` and use
  `LocalDateTime.now(clock)`; never call `LocalDateTime.now()` bare in code that compares
  against client-supplied times. `ClockConfigTest` forces a non-Seoul JVM default to catch
  a regression here — the dev host is already KST, so a naive assertion would pass anyway.

## Branching & CI/CD

- Default branch is `main`; active development branch is `develop`. PRs target `develop`.
- **CI** (`.github/workflows/test.yml`): runs `./gradlew test` on PRs into `develop`,
  injecting `application.yml` from the `APPLICATION` secret. That secret must carry the
  current schema (`app.kakao.apikey`, `app.odsay.apikey`, `spring.cors.allowed-origins`) —
  it is the only source of config, since no `application.yml` is committed.
- **CD** (`.github/workflows/deployment.yml`): on PR *merge*, builds a Docker image, pushes
  to Docker Hub, then SSHes to the host to redeploy. The container runs the
  `*-SNAPSHOT.jar` on port 8080.
