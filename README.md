# time-to-go

A Spring Boot (Kotlin) REST backend that answers **"when should I leave?"**. Given a start
place, an end place, a target arrival time, and a transportation mode, it computes the latest
departure time and the public-transit route.

It has **no database** — every response is built from two official APIs fetched live:

- **[Kakao Local](https://developers.kakao.com/docs/latest/en/local/dev-guide)** — place name → coordinates / address.
- **[ODsay](https://lab.odsay.com/guide/releaseReference)** — public-transit routing (quota ~1,000 calls/day).

Only **public transit** (`PUBTRANS`) is implemented; the other `Transportation` values exist
for request compatibility only.

## Architecture

```mermaid
flowchart LR
    Client([Client])

    subgraph app["time-to-go (Spring Boot / Kotlin)"]
        direction TB
        PC["PlaceController<br/>GET /places"]
        NC["NavigatorController<br/>GET /departure-time"]

        PS["PlaceService"]
        NS["NavigatorService<br/>(transit-only orchestrator)"]
        OS["OdsayService"]
        TC["TransitColors<br/>(line → hex)"]
        Conv["PlaceConverter<br/>PlaceInput → Place"]

        GEH["GlobalExceptionHandler<br/>CustomException → 400"]
    end

    Kakao[("Kakao Local API")]
    ODsay[("ODsay API")]

    Client -->|placeName, long?, lat?| PC
    Client -->|query params| NC

    PC --> PS
    NC --> Conv
    NC --> NS
    NS -->|coords missing only| PS
    NS --> OS
    OS --> TC

    PS -->|"Authorization: KakaoAK"| Kakao
    OS -->|"apiKey in query string"| ODsay

    PC -.throws.-> GEH
    NC -.throws.-> GEH
    GEH -.->|400 ErrorResponse| Client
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

### Errors

Any user-facing failure is thrown as a `CustomException` and mapped by
`GlobalExceptionHandler` to **HTTP 400** with an `ErrorResponse` body. The (Korean) message is
intended to be shown to the client.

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

> A `403 "Invalid CORS request"` instead means the request `Origin` is not in
> `spring.cors.allowed-origins` (see below) — it is not an `ErrorResponse`.

## Running locally

See [`CLAUDE.md`](./CLAUDE.md) for full build/run/config details. In short:

1. Copy [`application.yml.example`](./application.yml.example) to `application.yml` and fill in
   your API keys, or keep the placeholders and supply keys via environment variables.
2. Source your environment file:

```bash
set -a; source ./.env; set +a      # KAKAO_API_KEY / ODSAY_API_KEY / CORS_ALLOWED_ORIGINS
JAVA_HOME=<jdk17-21> ./gradlew bootRun
```

Example `.env`:

```bash
KAKAO_API_KEY=your-kakao-rest-api-key
ODSAY_API_KEY=your-odsay-api-key
CORS_ALLOWED_ORIGINS=https://time-to-go.seheon.kr,http://localhost:3000
```

`application.yml` is gitignored and not committed; supply `app.kakao.apikey`,
`app.odsay.apikey`, and `spring.cors.allowed-origins`. Build with JDK 17–21 (the Kotlin 1.9.23
Gradle plugin cannot run under JDK 25+).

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
