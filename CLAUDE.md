# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

`time-to-go` is a Spring Boot (Kotlin) REST backend that answers "when should I leave?".
Given a start place, an end place, a target arrival time, and a transportation mode, it
computes the latest departure time and the route. It has **no database** — all data is
scraped live from Naver Map's internal (undocumented) web APIs.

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
  `25.0.2`-style version error before compiling). Build with JDK 17: `JAVA_HOME=<jdk17> ./gradlew …`.
- REST endpoints (default port 8080):
  - `GET /api/places?placeName=&long=&lat=` → `[Place]` (`long`/`lat` optional).
  - `POST /api/departure-time` (JSON body, see `navigator/DepartureTimeRequest`) → `Path`.

### Required local config (gitignored)

`application.yml` is **not** committed. CI/CD inject it from a secret. The committed
`src/main/resources/application.yml` is partial (it lacks `app.naver.url.arrival-time.bike`,
which `ArrivalTimeProperties` requires via `lateinit` and will fail startup if missing).
You must supply a full `application.yml` with all of:
- `app.naver.url.place-name`
- `app.naver.url.arrival-time.pubtrans`
- `app.naver.url.arrival-time.bike`

These are URL templates (see `config/*Properties.kt`) with placeholders like `{placeName}`,
`{encodedStartPlace}`, `{encodedEndPlace}`, and the literal token `departureTimeFormatted`
that the services string-replace at request time.

Note: `DataSourceAutoConfiguration` is excluded in `application.yml` — JPA is on the
classpath but no datasource is configured; do not assume a persistence layer exists.

## Architecture

REST controllers → service layer that scrapes Naver Map → typed JSON results.

- **`place/PlaceController`** (`GET /api/places`) and **`navigator/NavigatorController`**
  (`POST /api/departure-time`) — the two `@RestController` entry points. The departure-time
  request body deserializes into `navigator/DepartureTimeRequest` (two `PlaceInput`s + an
  ISO `arrivalTime` + a `Transportation` enum); `PlaceConverter` maps `PlaceInput` → `Place`.
  Note `Place.longitude`/`latitude` are `Double?`, so they serialize as JSON **numbers**.
- **`place/PlaceService`** — resolves a free-text place name (+ optional lon/lat) to a
  concrete `Place` (id, coords, address) by hitting Naver's place search API and parsing
  JSON with **Gson**.
- **`navigator/NavigatorService`** — orchestrator. `getDepartureTime` finds the right
  departure by *iterative search*: it repeatedly calls the pubtrans API, measures the gap
  between estimated and target arrival, and adjusts departure by that delta (caps at ~20
  iterations / 600s threshold). `getPath` returns the route breakdown.
- **`navigator/MapService<T>`** — the per-mode abstraction. Two implementations are
  injected **by `@Qualifier`**, not by type:
  - `PubtransService` (`@Qualifier("pubtrans")`, `MapService<LocalDateTime>`) — returns an
    arrival timestamp; also implements `getRoutes` (parsed with **kotlinx.serialization**).
  - `BikeService` (`@Qualifier("bike")`, `MapService<Long>`) — returns a duration in
    seconds; `getRoutes` is a `TODO()` (unimplemented — will throw if called).
  - Modes `CAR` and `WALK` exist in the `Transportation` enum but are **not implemented**;
    they hit the `else ->` branch and throw `CustomException`.
- **`navigator/ArrivalTimeResult`** — sealed class (`PubtransArrivalTime` vs
  `BikeArrivalTime`) reflecting the two `MapService<T>` return shapes; `when` branches over
  it are exhaustive, so adding a mode means adding a subclass.

### External-API scraping conventions (important)

- Every outbound call sets `User-Agent` (`place/PlaceService.USER_AGENT`) to a desktop
  Chrome string to avoid being blocked.
- Responses are parsed two different ways across the codebase: **Gson** in `place/`,
  **kotlinx.serialization** (`Json.parseToJsonElement`) in `navigator/PubtransService`.
  Some parsing is brittle string splitting (`response.split("\"arrivalTime\":")[1]...`).
  This is inherent to scraping an undocumented API — when Naver changes its response shape,
  these break. Wrap new parsing in try/catch and rethrow `CustomException`.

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

## Branching & CI/CD

- Default branch is `main`; active development branch is `develop`. PRs target `develop`.
- **CI** (`.github/workflows/test.yml`): runs `./gradlew test` on PRs into `develop`,
  injecting `application.yml` from the `APPLICATION` secret.
- **CD** (`.github/workflows/deployment.yml`): on PR *merge*, builds a Docker image, pushes
  to Docker Hub, then SSHes to the host to redeploy. The container runs the
  `*-SNAPSHOT.jar` on port 8080.
