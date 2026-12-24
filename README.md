# time-to-go

A Spring Boot (Kotlin) REST backend that answers **"when should I leave?"**. Given a start
place, an end place, a target arrival time, and a transportation mode, it computes the latest
departure time and the public-transit route.

It answers that question in two ways:

- **One-shot** — `GET /departure-time` computes a departure time and route, once.
- **Monitored** — `POST /journeys` keeps the answer up to date against live transit delays and
  pushes a notification when it is actually time to go. See
  [Journey lifecycle](#journey-lifecycle).

It has **no database.** Route and place data are fetched live from external APIs, and journeys
live in an in-memory store that does **not** survive a restart:

- **[Kakao Local](https://developers.kakao.com/docs/latest/en/local/dev-guide)** — place name → coordinates / address.
- **[ODsay](https://lab.odsay.com/guide/releaseReference)** — public-transit routing (quota ~1,000 calls/day).
- **Seoul realtime arrivals** (`swopenAPI.seoul.go.kr`) — live subway wait at the first boarding stop.
- **TAGO** (MOLIT) — live bus arrivals; wired for but not yet calling, so bus legs currently contribute a 0-second delay.

Only **public transit** (`PUBTRANS`) is implemented; the other `Transportation` values exist
for request compatibility only.

All times crossing the API are zone-less `LocalDateTime` values interpreted as **Asia/Seoul**,
regardless of the server's own timezone — the service routes Seoul buses and subways, and the
production container runs in UTC. See `config/ClockConfig`.

## Architecture

```mermaid
flowchart LR
    Client([Client])

    subgraph app["time-to-go (Spring Boot / Kotlin)"]
        direction TB
        PC["PlaceController<br/>GET /places"]
        NC["NavigatorController<br/>GET /departure-time"]
        JC["JourneyController<br/>POST/DELETE /journeys"]

        PS["PlaceService"]
        NS["NavigatorService<br/>(transit-only orchestrator)"]
        OS["OdsayService"]
        TC["TransitColors<br/>(line → hex)"]
        Conv["PlaceConverter<br/>PlaceInput → Place"]

        JR[("JourneyRepository<br/>in-memory, atomic")]
        JS["JourneyScheduler<br/>every 30s"]
        JM["JourneyMonitorService<br/>recompute leaveBy"]
        LT["LiveTransitService"]
        PN["PushNotificationSender<br/>(stubbed)"]

        GEH["GlobalExceptionHandler<br/>CustomException → 400<br/>ConflictException → 409"]
    end

    Kakao[("Kakao Local API")]
    ODsay[("ODsay API")]
    Live[("Seoul realtime<br/>+ TAGO")]

    Client -->|placeName, long?, lat?| PC
    Client -->|query params| NC
    Client -->|JSON body| JC

    PC --> PS
    NC --> Conv
    NC --> NS
    NS -->|coords missing only| PS
    NS --> OS
    OS --> TC

    JC --> Conv
    JC --> NS
    JC -->|tick once at creation| JM
    JC -->|createForDevice| JR

    JS -->|findActive| JR
    JS --> JM
    JS -->|only if CAS won| PN
    JM --> LT

    PS -->|"Authorization: KakaoAK"| Kakao
    OS -->|"apiKey in query string"| ODsay
    LT --> Live

    PC -.throws.-> GEH
    NC -.throws.-> GEH
    JC -.throws.-> GEH
    GEH -.->|ErrorResponse| Client
```

### Departure-time request flow

```mermaid
sequenceDiagram
    participant C as Client
    participant NC as NavigatorController
    participant NS as NavigatorService
    participant PS as PlaceService
    participant K as Kakao Local
    participant OS as OdsayService
    participant O as ODsay

    C->>NC: GET /departure-time?departure_...&arrival_...
    NC->>NC: PlaceConverter maps PlaceInput → Place
    NC->>NS: getDeparturePath(start, end, arrivalTime, transportation)
    alt transportation != PUBTRANS
        NS-->>C: 400 "현재는 대중교통 길찾기만 지원해요."
    end
    opt coordinates missing on a Place
        NS->>PS: getPlace(name)
        PS->>K: keyword search
        K-->>PS: documents[0]
        PS-->>NS: resolved Place (coords)
    end
    NS->>OS: search(start, end)
    OS->>O: searchPubTransPathT(SX,SY,EX,EY)
    O-->>OS: path[0] { info.totalTime, subPath[] }
    OS-->>NS: TransitResult(totalTimeSeconds, routes)
    NS->>NS: departureTime = arrivalTime − totalTime
    NS-->>C: 200 Path(departureTime, duration, routes)
```

> ODsay returns a **static** trip time (no schedule / last-train awareness), so the latest
> departure is simply `arrivalTime − totalTime` from a **single** ODsay call — there is no
> iterative search.

## Journey lifecycle

A **journey** is a monitored trip. Where `GET /departure-time` answers once and forgets, a
journey is a living object: a background scheduler re-computes its departure time against live
transit delays and pushes a notification when it is time to leave.

A device may hold **one living journey at a time**. `deviceId` is the identity — this service
has no auth and no user table, and `deviceToken` is an APNs push token, not a credential.

### States

`MonitoringState` has four values, but only three are reachable today — `PENDING` is declared
and never assigned.

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: POST /journeys<br/>(validated, routed, ticked once)

    ACTIVE --> ACTIVE: scheduler tick<br/>recompute leaveBy
    ACTIVE --> COMPLETED: now ≥ leaveBy<br/>(departure time reached)
    ACTIVE --> CANCELLED: DELETE /journeys/{id}

    COMPLETED --> [*]
    CANCELLED --> [*]

    note right of ACTIVE
        The only state the scheduler
        polls. Occupies the device's
        single journey slot.
    end note

    note right of COMPLETED
        Both terminal states keep the
        record and free the device to
        create a new journey.
    end note
```

Neither terminal state deletes anything: `DELETE` flips the record to `CANCELLED` rather than
removing it, so a cancelled journey stays inspectable. What both do is release the device's
slot — `findActiveByDeviceId` only matches `ACTIVE`.

### Creation

```mermaid
sequenceDiagram
    participant C as Client
    participant JC as JourneyController
    participant R as JourneyRepository
    participant NS as NavigatorService
    participant M as JourneyMonitorService

    C->>JC: POST /journeys
    JC->>JC: validate(request)
    Note over JC: 400 on a past deadline, blank<br/>device fields, or negative minutes
    JC->>R: findActiveByDeviceId(deviceId)
    Note over JC,R: quota fast path — 409 here costs<br/>no ODsay call
    JC->>NS: getDeparturePath(...)
    NS-->>JC: Path(duration, routes)
    JC->>JC: wrap as one CandidateRoute
    JC->>M: tick(journey, now)
    Note over M: anchors leaveBy immediately, so the<br/>201 already carries it
    JC->>R: createForDevice(journey)
    Note over R: atomic check-and-insert;<br/>null → 409
    JC-->>C: 201 JourneyResponse
```

The conflict is checked **twice on purpose**. The early `findActiveByDeviceId` is an
optimisation that avoids burning ODsay quota on a request that is going to be rejected; the
`createForDevice` insert is the actual guarantee, because two concurrent creates can both pass
the early check. Neither replaces the other.

The journey is ticked once during creation so the response already carries `leaveBy` and
`selectedRouteId`, instead of the client waiting up to 30 seconds for the scheduler's first pass.

### The monitoring loop

`JourneyScheduler` runs every **30 seconds**, takes every `ACTIVE` journey, and asks
`shouldPoll` whether this one is due. Polling tightens as departure approaches:

| Time until `leaveBy` | Poll interval |
|----------------------|---------------|
| more than 30 min | not polled |
| 30 → 10 min | every 2 min |
| 10 → 3 min | every 1 min |
| 3 → 0 min | every 30 s |
| at or past `leaveBy` | every pass |

A journey with no `lastPolledAt` or no `leaveBy` yet is always polled, so the first tick always
runs.

Each tick recomputes, for every candidate route:

```
leaveBy = arrivalDeadline − (baseDuration + liveDelay + destinationBuffer + firstFloorEgress)
```

`liveDelay` is the wait for the next vehicle at the candidate's **first** boarding stop — from
the Seoul realtime API for subway legs, and from TAGO for bus legs (currently stubbed to 0).
Later legs contribute nothing, because ODsay's `totalTime` already includes average transfer
waits. Subway waits are capped at 30 minutes.

The journey then anchors on the candidate with the **latest** `leaveBy` — the safest one, i.e.
the route that lets you leave last.

### Writes are conditional

The tick reads a journey, makes an HTTP call that can take up to ~10 seconds, then writes back.
A `DELETE` arriving inside that window would otherwise be silently overwritten by the stale
snapshot, resurrecting a cancelled journey. So the scheduler writes with a compare-and-set
(`saveIfUnchanged`) and, if it loses, **skips alerting entirely** and lets the next tick
reconcile.

That makes alerts at-most-once rather than at-least-once — a deliberate trade. Sending "time to
leave!" for a journey the user just cancelled is worse than missing one 30-second tick.

### Alerts

Three pushes fire from a tick, and only after its write has won:

| Alert | Fires when |
|-------|------------|
| Route change | the anchored candidate changed since the last tick |
| Buffer consumed | a live delay appeared or changed |
| Departure | `leaveBy` is within `notificationLeadTimeMinutes` — **once per journey**, latched by `departureAlertSent` |

> Delivery is currently a stub: `LoggingPushNotificationSender` logs each alert instead of
> sending it, pending an Apple Developer Program membership and APNs key. The monitoring loop
> around it is complete and tested — swapping in a real APNs client changes no caller.

## API

Base path: `/` · default port `8080` · responses are `application/json`.

### `GET /places`

Resolve a free-text place name to concrete places (id, coordinates, address) via Kakao Local.

| Query param | Type | Required | Description |
|-------------|--------|----------|-------------|
| `placeName` | string | yes | Free-text place/keyword to search. |
| `long` | string | no | Longitude bias; when both `long` and `lat` are given, results are sorted by distance within ~20 km. |
| `lat` | string | no | Latitude bias (paired with `long`). |

**200** → `Place[]`

```json
[
  {
    "longitude": 127.027619,
    "latitude": 37.497952,
    "id": "8133275",
    "name": "강남역 2호선",
    "address": "서울 강남구 강남대로 396"
  }
]
```

**Example**

```bash
curl "http://localhost:8080/places?placeName=강남역&long=127.02&lat=37.49"
```

### `GET /departure-time`

Compute the latest departure time and the transit route for a target arrival time.

**Query params**

| Query param | Type | Required | Description |
|-------------|------|----------|-------------|
| `departure_longitude` | number | no | Start longitude. Provide with `departure_latitude` to skip Kakao lookup. |
| `departure_latitude` | number | no | Start latitude. Provide with `departure_longitude` to skip Kakao lookup. |
| `departure_id` | string | yes | Start place id. |
| `departure_name` | string | yes | Start place name; used for Kakao lookup when coordinates are missing. |
| `departure_address` | string | yes | Start address. |
| `arrival_longitude` | number | no | End longitude. Provide with `arrival_latitude` to skip Kakao lookup. |
| `arrival_latitude` | number | no | End latitude. Provide with `arrival_longitude` to skip Kakao lookup. |
| `arrival_id` | string | yes | End place id. |
| `arrival_name` | string | yes | End place name; used for Kakao lookup when coordinates are missing. |
| `arrival_address` | string | yes | End address. |
| `arrival_time` | string | yes | Target arrival time as ISO-8601 `LocalDateTime`, e.g. `2026-06-23T09:00:00`. |
| `transportation` | enum | yes | One of `PUBTRANS`, `BIKE`, `CAR`, `WALK` — only `PUBTRANS` is implemented. |

Provide each `*_longitude`/`*_latitude` pair to skip the Kakao lookup. If either coordinate is
omitted for a place, its `*_name` is resolved via Kakao first.

**200** → `Path`

| Field | Type | Description |
|-------|------|-------------|
| `departureTime` | string (`LocalDateTime`) | Latest time to leave = `arrivalTime − duration`. |
| `duration` | int | Total trip time, in **seconds**. |
| `routes` | `Route[]` | Ordered leg-by-leg breakdown. |

`Route`: `{ "type": "SUBWAY" | "BUS" | "WALKING" | "ETC", "duration": <seconds>, "vehicles": Vehicle[] }`
(walking legs have an empty `vehicles` array).

`Vehicle`: `{ "name", "color", "darkColor", "departure", "arrival" }` — `name` is the line/bus
number, `color`/`darkColor` are best-effort hex from `TransitColors` (ODsay supplies none),
`departure`/`arrival` are the boarding/alighting stop names.

```json
{
  "departureTime": "2026-06-23T08:23:00",
  "duration": 2220,
  "routes": [
    { "type": "WALKING", "duration": 180, "vehicles": [] },
    {
      "type": "SUBWAY", "duration": 1860,
      "vehicles": [
        { "name": "수도권 2호선", "color": "#00A84D", "darkColor": "#00A84D",
          "departure": "강남역", "arrival": "서울역" }
      ]
    },
    { "type": "WALKING", "duration": 180, "vehicles": [] }
  ]
}
```

**Example**

```bash
curl --get "http://localhost:8080/departure-time" \
  --data-urlencode "departure_longitude=127.027619" \
  --data-urlencode "departure_latitude=37.497952" \
  --data-urlencode "departure_id=8133275" \
  --data-urlencode "departure_name=강남역" \
  --data-urlencode "departure_address=서울 강남구 강남대로 396" \
  --data-urlencode "arrival_longitude=126.972559" \
  --data-urlencode "arrival_latitude=37.555134" \
  --data-urlencode "arrival_id=8159113" \
  --data-urlencode "arrival_name=서울역" \
  --data-urlencode "arrival_address=서울 중구 한강대로 405" \
  --data-urlencode "arrival_time=2026-06-23T09:00:00" \
  --data-urlencode "transportation=PUBTRANS"
```

### `POST /journeys`

Create a journey and start monitoring it. See [Journey lifecycle](#journey-lifecycle) for what
happens next.

**Body** (`application/json`)

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `departure` | object | yes | `{ longitude, latitude, id, name, address }` — coordinates optional, resolved via Kakao when absent. |
| `destination` | object | yes | Same shape as `departure`. |
| `arrivalDeadline` | string (`LocalDateTime`) | yes | When you must arrive, Seoul time. Must be in the future. |
| `deviceId` | string | yes | Device identity; holds the one-journey-per-device slot. |
| `deviceToken` | string | yes | APNs push token. Never echoed back in the response. |
| `destinationBufferMinutes` | int | yes | Slack at the destination. Non-negative. |
| `firstFloorEgressMinutes` | int | yes | Time to get out of your building. Non-negative. |
| `notificationLeadTimeMinutes` | int | yes | How early the departure push fires. Non-negative. |
| `arrivalNotificationThresholdMinutes` | int | yes | Arrival-alert threshold. Non-negative. |

**201** → `JourneyResponse`

| Field | Type | Description |
|-------|------|-------------|
| `id` | string | Generated journey id; use it to cancel. |
| `monitoringState` | enum | `ACTIVE`, `COMPLETED`, or `CANCELLED`. |
| `leaveBy` | string \| null | Latest time to leave, already computed at creation. |
| `selectedRouteId` | string \| null | The anchored candidate's id. |
| `candidateRoutes` | `CandidateRoute[]` | `{ id, routes, baseDurationSeconds }`; `routes` uses the same `Route`/`Vehicle` shapes as `/departure-time`. |
| `lastLiveDelaySeconds` | int | Live delay folded into the current `leaveBy`. |
| `arrivalDeadline`, `departureLocation`, `destination`, the four minute fields, `deviceId`, `createdAt` | | Echoed back as stored. |

The response is **not** the internal record: it deliberately omits `deviceToken` (a credential),
`lastPolledAt` and `departureAlertSent` (scheduler bookkeeping). Do not build clients against
those.

```bash
curl -X POST http://localhost:8080/journeys \
  -H "Content-Type: application/json" \
  -d '{
    "departure": {"longitude": 126.9707, "latitude": 37.5547, "id": "8133484",
                  "name": "서울역", "address": "서울 용산구 한강대로 405"},
    "destination": {"longitude": 127.0276, "latitude": 37.4979, "id": "21160735",
                    "name": "강남역", "address": "서울 강남구 강남대로 396"},
    "arrivalDeadline": "2026-06-23T09:00:00",
    "deviceId": "device-1",
    "deviceToken": "apns-token-1",
    "destinationBufferMinutes": 5,
    "firstFloorEgressMinutes": 2,
    "notificationLeadTimeMinutes": 10,
    "arrivalNotificationThresholdMinutes": 3
  }'
```

### `DELETE /journeys/{id}`

Cancel a journey, freeing the device to create a new one.

**204** — no body. Returned whether or not the id exists: the endpoint is idempotent, so
re-running it is safe. The journey is flipped to `CANCELLED`; the record is not deleted.

There is no ownership check — any caller who knows an id can cancel it, consistent with the
rest of this service having no auth.

```bash
curl -X DELETE http://localhost:8080/journeys/3f1c2e5a-...
```

### Errors

Any user-facing failure is thrown as a `CustomException` and mapped by
`GlobalExceptionHandler` to **HTTP 400** with an `ErrorResponse` body. The (Korean) message is
intended to be shown to the client. `ConflictException` maps the same way to **HTTP 409**.

```json
{ "message": "장소를 찾을 수 없어요. 올바른 장소를 입력했는지 확인해 주세요." }
```

| Situation | Message |
|-----------|---------|
| No Kakao result for a place name | 장소를 찾을 수 없어요. 올바른 장소를 입력했는지 확인해 주세요. |
| Kakao request failed | 장소 검색에 실패했어요. 잠시 후 다시 시도해 주세요. |
| Non-`PUBTRANS` mode requested | 현재는 대중교통 길찾기만 지원해요. |
| ODsay found no route | 대중교통 경로를 찾을 수 없어요. |
| ODsay request failed | 대중교통 경로 계산에 실패했어요. 잠시 후 다시 시도해 주세요. |
| `arrivalDeadline` not in the future | 도착 시간이 이미 지났어요. 미래 시간으로 다시 설정해 주세요. |
| Blank `deviceId` or `deviceToken` | 기기 정보가 올바르지 않아요. |
| A negative minute field | 여유 시간은 0분 이상이어야 해요. |
| **409** — device already has a living journey | 이미 진행 중인 여정이 있어요. 기존 여정을 취소한 뒤 다시 시도해 주세요. |

> A `403 "Invalid CORS request"` instead means the request `Origin` is not in
> `spring.cors.allowed-origins` (see below) — it is not an `ErrorResponse`.

## Running locally

See [`CLAUDE.md`](./CLAUDE.md) for full build/run/config details. In short:

1. Copy [`application.yml.example`](./application.yml.example) to `application.yml` and fill in
   your API keys, or keep the placeholders and supply keys via environment variables.
2. Source your environment file:

```bash
set -a; source ./.env; set +a
JAVA_HOME=<jdk17-21> ./gradlew bootRun
```

Example `.env`:

```bash
KAKAO_API_KEY=your-kakao-rest-api-key
ODSAY_API_KEY=your-odsay-api-key
TAGO_API_KEY=your-tago-service-key
SEOUL_API_KEY=your-seoul-open-data-key
CORS_ALLOWED_ORIGINS=https://time-to-go.seheon.kr,http://localhost:3000
```

`application.yml` is gitignored and not committed; supply `app.kakao.apikey`,
`app.odsay.apikey`, `app.tago.apikey`, `app.seoul.apikey`, and `spring.cors.allowed-origins`.
All four API keys bind via `lateinit`, so **startup fails if any is missing** — even the TAGO
key, whose caller is still stubbed. Build with JDK 17–21 (the Kotlin 1.9.23 Gradle plugin
cannot run under JDK 25+).

## Deployment note

The production `application.yml` is injected from the GitHub `APPLICATION` secret in CI/CD.
Update that secret to include the production frontend origin:

```yaml
spring:
  cors:
    allowed-origins:
      - https://time-to-go.seheon.kr
```

Add any additional origins (for example `http://localhost:3000` for local development) as needed.
