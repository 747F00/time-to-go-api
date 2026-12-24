# Live Transit Delay (TAGO bus + Seoul subway) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the two zero-returning stubs in `LiveTransitService` with real live-arrival lookups: TAGO (data.go.kr) for bus, Seoul realtime subway API for subway, using the **first-leg wait model** — delay = seconds until the next matching vehicle arrives at the journey's first transit boarding point; later legs contribute 0.

**Architecture:** `JourneyMonitorService.tick()` switches from summing per-`Route` delays to one per-candidate call, `LiveTransitService.fetchFirstLegWaitSeconds(journey, candidate)`. That method finds the candidate's first BUS/SUBWAY leg and dispatches: SUBWAY → one Seoul realtime-arrival call by station name; BUS → TAGO 3-call chain (nearby-stop by journey departure coords → routes through that stop → arrival countdown for the matched route), with the static resolution steps cached in-memory. Every external failure returns 0 with a warn log — the monitoring loop must never throw.

**Tech Stack:** Kotlin 1.9.23 / Spring Boot 3.2.4, `java.net.URL` + kotlinx.serialization JSON parsing (same pattern as `OdsayService`), JUnit 5. No new dependencies.

## Global Constraints

- Branch: `feat/v2-live-monitoring` (already checked out; commit there, do NOT push or open a PR).
- Build with the repo's pinned JDK: `gradle.properties` already sets `org.gradle.java.home=/usr/lib/jvm/java-21-openjdk` — just run `./gradlew`, never override JAVA_HOME.
- ktlint is a build gate (`./gradlew build`). `.editorconfig` allows wildcard imports — do not "fix" them.
- All-new config follows the existing pattern: `@Configuration @ConfigurationProperties(prefix="app.<name>") class <Name>Properties { lateinit var apikey: String }` + `${<NAME>_API_KEY:}` placeholders in **three** yml files: `src/main/resources/application.yml`, `application.yml.example`, and literal test values in `src/test/resources/application.yml` (lateinit + Spring context test = startup failure if missing).
- Keys already exist in the gitignored `.env`: `TAGO_API_KEY`, `SEOUL_API_KEY`. Never print their values; run gradle after `set -a; source ./.env; set +a` when a live call is needed.
- Scheduler-path errors: log + return 0. `CustomException` is only for user-facing request paths.
- Package: everything new goes in `org.f00.timetogo.journey` (inside `LiveTransitService.kt` — no new files beyond tests).
- **User action (not a task):** the CI/CD `APPLICATION` GitHub secret must gain `app.tago.apikey` and `app.seoul.apikey` before this merges — flag at the end.

---

### Task 1: Probe both live APIs and pin down real response shapes

**Files:** none created (findings recorded in `/tmp` scratch only; they feed the fixture JSON in Tasks 3–4).

**Interfaces:**
- Consumes: `.env` keys `SEOUL_API_KEY`, `TAGO_API_KEY`.
- Produces: confirmed endpoint URLs, confirmed param casings, one saved sample JSON response per endpoint, and the answer to "is TAGO_API_KEY the URL-encoded variant?" (data.go.kr issues both; a key containing `%2B`/`%3D` is pre-encoded — use it verbatim in URLs; otherwise pass it through `URLEncoder.encode`).

- [ ] **Step 1: Probe Seoul subway realtime arrival**

```bash
set -a; source ./.env; set +a
curl -s "http://swopenAPI.seoul.go.kr/api/subway/${SEOUL_API_KEY}/json/realtimeStationArrival/0/10/$(python3 -c "import urllib.parse;print(urllib.parse.quote('강남'))")" | head -c 2000
```

Expected: JSON with `realtimeArrivalList` array; each entry has `subwayId` (e.g. `"1002"`), `barvlDt` (string seconds-until-arrival), `trainLineNm`, `updnLine`. If instead you get `{"status":500,...}` or a `RESULT.CODE != INFO-000`, the key is wrong/expired — STOP and report to the user.

- [ ] **Step 2: Probe TAGO nearby-stop lookup**

```bash
curl -s "http://apis.data.go.kr/1613000/BusSttnInfoInqireService/getCrdntPrxmtSttnList?serviceKey=${TAGO_API_KEY}&gpsLati=37.4980&gpsLong=127.0276&_type=json" | head -c 2000
```

Expected: `{"response":{"header":{"resultCode":"00"...},"body":{"items":{"item":[{"citycode":...,"nodeid":"...","nodenm":"...","gpslati":...,"gpslong":...}]}}}}`. If you get `SERVICE_KEY_IS_NOT_REGISTERED` XML, retry with the key percent-encoded (or decoded) — record which form works.

- [ ] **Step 3: Probe TAGO routes-through-stop and arrival endpoints**

Using a `citycode`/`nodeid` from Step 2's output:

```bash
curl -s "http://apis.data.go.kr/1613000/BusRouteInfoInqireService/getSttnThrghRouteList?serviceKey=${TAGO_API_KEY}&cityCode=<citycode>&nodeid=<nodeid>&_type=json" | head -c 2000
curl -s "http://apis.data.go.kr/1613000/ArvlInfoInqireService/getSttnAcctoArvlPrearngeInfoList?serviceKey=${TAGO_API_KEY}&cityCode=<citycode>&nodeId=<nodeid>&_type=json" | head -c 2000
```

Expected: route list items with `routeid`/`routeno`; arrival items with `arrtime` (seconds), `routeid`, `routeno`. NOTE the inconsistent param casing (`nodeid` vs `nodeId`) — confirm each empirically; the code in Task 4 must use whatever the probe proves. Also note: `items.item` is an **array when multiple, bare object when single** — parsers must handle both.

- [ ] **Step 4: Record findings**

Write the four raw sample bodies to `/tmp/claude-1000/-home-seheon-Documents-github-747f00/5ee95e05-f21e-4ab8-9581-72509b825200/scratchpad/live-api-samples/` (one file per endpoint) for use as test fixtures. No commit for this task.

---

### Task 2: Switch the monitor contract to first-leg wait (stub still returns 0)

**Files:**
- Modify: `src/main/kotlin/org/f00/timetogo/journey/LiveTransitService.kt`
- Modify: `src/main/kotlin/org/f00/timetogo/journey/JourneyMonitorService.kt:45-73`
- Test: `src/test/kotlin/org/f00/timetogo/journey/JourneyMonitorServiceTest.kt`, `src/test/kotlin/org/f00/timetogo/journey/JourneySchedulerTest.kt`

**Interfaces:**
- Consumes: `Journey`, `CandidateRoute`, `Route` (unchanged).
- Produces: `LiveTransitService.fetchFirstLegWaitSeconds(journey: Journey, candidate: CandidateRoute): Int` (open), `LiveTransitService.firstTransitLeg(candidate: CandidateRoute): Route?` (internal), and `JourneyMonitorService.tick(journey, now, delayLookup: (CandidateRoute) -> Int)` (internal test seam). Tasks 3–4 fill in the dispatch targets.

- [ ] **Step 1: Update the two test files to the new contract (they will fail to compile — that's the failing state)**

In `JourneyMonitorServiceTest.kt`, replace the lambda in `adds live delay to total travel time` (line 129):

```kotlin
val updated = monitor.tick(journey, now) { if (it.id == "only") 180 else 0 }
```

(The other `{ 0 }` lambdas compile unchanged.)

In `JourneySchedulerTest.kt`, replace the fake (lines 36-38):

```kotlin
private class FixedDelayLiveTransitService(private val delaysByType: Map<String, Int>) : LiveTransitService() {
    override fun fetchFirstLegWaitSeconds(
        journey: Journey,
        candidate: CandidateRoute,
    ): Int = firstTransitLeg(candidate)?.let { delaysByType[it.type] } ?: 0
}
```

- [ ] **Step 2: Run tests to verify compile failure**

Run: `./gradlew compileTestKotlin`
Expected: FAIL — `fetchFirstLegWaitSeconds` unresolved.

- [ ] **Step 3: Rewrite LiveTransitService and JourneyMonitorService**

`LiveTransitService.kt` becomes:

```kotlin
package org.f00.timetogo.journey

import org.f00.timetogo.navigator.Route
import org.springframework.stereotype.Service

/**
 * Live "wait at the first boarding point" lookup (first-leg wait model).
 *
 * Delay = seconds until the next matching vehicle reaches the candidate's first
 * BUS/SUBWAY boarding stop; later legs contribute 0 because ODsay's totalTime
 * already includes average transfer waits. Bus countdowns come from the MOLIT
 * TAGO API, subway countdowns from the Seoul realtime-arrival API.
 */
@Service
open class LiveTransitService {
    open fun fetchFirstLegWaitSeconds(
        journey: Journey,
        candidate: CandidateRoute,
    ): Int {
        val leg = firstTransitLeg(candidate) ?: return 0
        return when (leg.type) {
            "BUS" -> fetchTagoBusWait(journey, leg)
            "SUBWAY" -> fetchSeoulSubwayWait(leg)
            else -> 0
        }
    }

    internal fun firstTransitLeg(candidate: CandidateRoute): Route? = candidate.routes.firstOrNull { it.type == "BUS" || it.type == "SUBWAY" }

    // ponytail: still stubbed; Task 4 wires the TAGO 3-call chain
    private fun fetchTagoBusWait(
        journey: Journey,
        leg: Route,
    ): Int = 0

    // ponytail: still stubbed; Task 3 wires the Seoul realtime-arrival call
    private fun fetchSeoulSubwayWait(leg: Route): Int = 0
}
```

`JourneyMonitorService.kt`: change the public `tick` delegation (line 48) and the internal seam (lines 58-68):

```kotlin
    fun tick(
        journey: Journey,
        now: LocalDateTime,
    ): Journey = tick(journey, now) { liveTransitService.fetchFirstLegWaitSeconds(journey, it) }
```

```kotlin
    internal fun tick(
        journey: Journey,
        now: LocalDateTime,
        delayLookup: (CandidateRoute) -> Int,
    ): Journey {
        if (journey.monitoringState != MonitoringState.ACTIVE) return journey
        if (!shouldPoll(journey, now)) return journey

        val evaluated =
            journey.candidateRoutes.map { candidate ->
                val liveDelaySeconds = delayLookup(candidate)
                ...  // rest of the body unchanged from current lines 69-73
```

Remove the now-unused `import org.f00.timetogo.navigator.Route` from `JourneyMonitorService.kt` if the compiler flags it (ktlint will).

- [ ] **Step 4: Run all journey tests**

Run: `./gradlew test --tests "org.f00.timetogo.journey.*"`
Expected: PASS — all 12 existing tests green under the new contract.

- [ ] **Step 5: Commit**

```bash
git add src/main/kotlin/org/f00/timetogo/journey src/test/kotlin/org/f00/timetogo/journey
git commit -m "refactor: live delay becomes per-candidate first-leg wait"
```

---

### Task 3: Seoul subway wait via realtime-arrival API

**Files:**
- Create: `src/main/kotlin/org/f00/timetogo/config/SeoulProperties.kt`
- Modify: `src/main/kotlin/org/f00/timetogo/journey/LiveTransitService.kt`
- Modify: `src/main/resources/application.yml`, `application.yml.example`, `src/test/resources/application.yml`
- Test: `src/test/kotlin/org/f00/timetogo/journey/LiveTransitServiceTest.kt` (new)

**Interfaces:**
- Consumes: `LiveTransitService.fetchSeoulSubwayWait(leg)` dispatch slot from Task 2; `Vehicle.name` = ODsay line name (e.g. `"2호선"`), `Vehicle.departure` = boarding station name.
- Produces: `internal fun parseSeoulArrivalSeconds(body: String, lineName: String): Int?` on `LiveTransitService`; constructor gains `private val seoul: SeoulProperties`. `MAX_WAIT_SECONDS = 1800` companion constant (shared with Task 4).

- [ ] **Step 1: Write the failing parser tests**

Create `LiveTransitServiceTest.kt`. Adjust the fixture to the real field shapes captured in Task 1 if they differ (field names below are the documented ones):

```kotlin
package org.f00.timetogo.journey

import org.f00.timetogo.config.SeoulProperties
import org.f00.timetogo.config.TagoProperties
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LiveTransitServiceTest {
    private val service = LiveTransitService(SeoulProperties().apply { apikey = "k" }, TagoProperties().apply { apikey = "k" })

    private val seoulBody =
        """
        {"realtimeArrivalList":[
          {"subwayId":"1002","updnLine":"상행","trainLineNm":"성수행","barvlDt":"240"},
          {"subwayId":"1002","updnLine":"하행","trainLineNm":"신도림행","barvlDt":"90"},
          {"subwayId":"1077","updnLine":"상행","trainLineNm":"신사행","barvlDt":"30"}
        ]}
        """.trimIndent()

    @Test
    fun `picks the soonest arrival on the matching line`() {
        assertEquals(90, service.parseSeoulArrivalSeconds(seoulBody, "2호선"))
    }

    @Test
    fun `unknown line name falls back to soonest arrival at the station`() {
        assertEquals(30, service.parseSeoulArrivalSeconds(seoulBody, "김포골드라인"))
    }

    @Test
    fun `error body yields null`() {
        assertNull(service.parseSeoulArrivalSeconds("""{"status":500,"message":"인증키 오류"}""", "2호선"))
    }
}
```

NOTE: this test constructs `TagoProperties` which doesn't exist until later in this task list — create BOTH property classes in Step 3 of this task so the test compiles (Task 4 then only adds logic, no new config).

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew compileTestKotlin`
Expected: FAIL — `SeoulProperties`/`TagoProperties`/`parseSeoulArrivalSeconds` unresolved.

- [ ] **Step 3: Implement config + parser + HTTP call**

`src/main/kotlin/org/f00/timetogo/config/SeoulProperties.kt` (and `TagoProperties.kt`, same shape, prefix `app.tago`):

```kotlin
package org.f00.timetogo.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration
@ConfigurationProperties(prefix = "app.seoul")
class SeoulProperties {
    lateinit var apikey: String
}
```

Add to `src/main/resources/application.yml` and `application.yml.example` under `app:`:

```yaml
  tago:
    apikey: ${TAGO_API_KEY:}
  seoul:
    apikey: ${SEOUL_API_KEY:}
```

Add to `src/test/resources/application.yml` under `app:`:

```yaml
  tago:
    apikey: test-tago-key
  seoul:
    apikey: test-seoul-key
```

In `LiveTransitService.kt` — constructor + subway implementation (keep the Task 2 shape otherwise):

```kotlin
@Service
open class LiveTransitService(
    private val seoul: SeoulProperties,
    private val tago: TagoProperties,
) {
    companion object {
        private const val SEOUL_ARRIVAL_URL = "http://swopenAPI.seoul.go.kr/api/subway"
        internal const val MAX_WAIT_SECONDS = 1800

        // Seoul realtime API subwayId per ODsay line name; unknown lines fall back to any-line matching.
        private val SUBWAY_IDS =
            mapOf(
                "1호선" to "1001", "2호선" to "1002", "3호선" to "1003", "4호선" to "1004",
                "5호선" to "1005", "6호선" to "1006", "7호선" to "1007", "8호선" to "1008",
                "9호선" to "1009", "경의중앙선" to "1063", "공항철도" to "1065", "경춘선" to "1067",
                "수인분당선" to "1075", "신분당선" to "1077", "경강선" to "1081", "우이신설선" to "1092",
                "서해선" to "1093", "GTX-A" to "1032",
            )
    }

    private val log = LoggerFactory.getLogger(LiveTransitService::class.java)

    private fun fetchSeoulSubwayWait(leg: Route): Int {
        val station = leg.vehicles.firstOrNull()?.departure?.removeSuffix("역")?.takeIf { it.isNotBlank() } ?: return 0
        val body =
            try {
                val encoded = URLEncoder.encode(station, "UTF-8")
                URL("$SEOUL_ARRIVAL_URL/${seoul.apikey}/json/realtimeStationArrival/0/10/$encoded")
                    .openConnection().getInputStream().bufferedReader().readText()
            } catch (e: Exception) {
                log.warn("seoul subway arrival fetch failed station={}", station, e)
                return 0
            }
        val wait = parseSeoulArrivalSeconds(body, leg.vehicles.first().name) ?: return 0
        return wait.coerceIn(0, MAX_WAIT_SECONDS)
    }

    internal fun parseSeoulArrivalSeconds(
        body: String,
        lineName: String,
    ): Int? =
        try {
            val arrivals =
                Json.parseToJsonElement(body).jsonObject["realtimeArrivalList"]?.jsonArray
                    ?.map { it.jsonObject } ?: return null
            val subwayId = SUBWAY_IDS[lineName]
            val matching = if (subwayId == null) arrivals else arrivals.filter { it["subwayId"]?.jsonPrimitive?.content == subwayId }
            matching.mapNotNull { it["barvlDt"]?.jsonPrimitive?.content?.toIntOrNull() }.filter { it > 0 }.minOrNull()
        } catch (e: Exception) {
            log.warn("seoul subway arrival parse failed", e)
            null
        }
```

Imports needed: `org.f00.timetogo.config.SeoulProperties`, `org.f00.timetogo.config.TagoProperties`, `org.slf4j.LoggerFactory`, `kotlinx.serialization.json.*`, `java.net.URL`, `java.net.URLEncoder`.

Also update `JourneySchedulerTest.kt`'s fake construction (super now takes args):

```kotlin
private class FixedDelayLiveTransitService(private val delaysByType: Map<String, Int>) :
    LiveTransitService(SeoulProperties().apply { apikey = "k" }, TagoProperties().apply { apikey = "k" }) {
```

and `JourneyMonitorServiceTest.kt` line 13:

```kotlin
private val liveTransitService = LiveTransitService(SeoulProperties().apply { apikey = "k" }, TagoProperties().apply { apikey = "k" })
```

- [ ] **Step 4: Run tests**

Run: `./gradlew test --tests "org.f00.timetogo.journey.*" --tests "org.f00.timetogo.TimeToGoApplicationTests"`
Expected: PASS — 15 journey tests + context load (context test proves the new `lateinit` props bind).

- [ ] **Step 5: One live smoke check (read-only, no commit of output)**

```bash
set -a; source ./.env; set +a
./gradlew test --tests "org.f00.timetogo.journey.*"
```

Then a direct curl for 강남/2호선 as in Task 1 Step 1 to eyeball that `barvlDt` values are in the range the parser expects.

- [ ] **Step 6: Commit**

```bash
git add src/main/kotlin/org/f00/timetogo src/test/kotlin/org/f00/timetogo src/main/resources/application.yml src/test/resources/application.yml application.yml.example
git commit -m "feat: live subway wait from Seoul realtime-arrival API"
```

---

### Task 4: TAGO bus wait via nearby-stop → route → arrival chain

**Files:**
- Modify: `src/main/kotlin/org/f00/timetogo/journey/LiveTransitService.kt`
- Test: `src/test/kotlin/org/f00/timetogo/journey/LiveTransitServiceTest.kt`

**Interfaces:**
- Consumes: `TagoProperties` (created in Task 3); `Journey.departureLocation: Place` (has `longitude`/`latitude`); `Vehicle.name` = bus number, `Vehicle.departure` = boarding stop name.
- Produces: on `LiveTransitService` — `internal data class TagoStop(val cityCode: String, val nodeId: String, val nodeName: String)`, `internal fun parseTagoStops(body: String): List<TagoStop>`, `internal fun parseTagoRouteId(body: String, busNumber: String): String?`, `internal fun parseTagoArrivalSeconds(body: String, routeId: String): Int?`, plus a private resolution cache.

- [ ] **Step 1: Write the failing parser tests**

Append to `LiveTransitServiceTest.kt` (adjust field names to Task 1's captured samples — especially whether `items.item` arrived as array or bare object, and numeric-vs-string types):

```kotlin
    private fun tagoWrap(items: String) = """{"response":{"header":{"resultCode":"00"},"body":{"items":{"item":$items}}}}"""

    @Test
    fun `parses nearby stops from array and bare-object item`() {
        val many = tagoWrap("""[{"citycode":23,"nodeid":"ICB164000186","nodenm":"동인천역"},{"citycode":23,"nodeid":"ICB164000187","nodenm":"신포시장"}]""")
        assertEquals(listOf("ICB164000186", "ICB164000187"), service.parseTagoStops(many).map { it.nodeId })

        val one = tagoWrap("""{"citycode":23,"nodeid":"ICB164000186","nodenm":"동인천역"}""")
        assertEquals(listOf("동인천역"), service.parseTagoStops(one).map { it.nodeName })
    }

    @Test
    fun `matches route id by bus number`() {
        val body = tagoWrap("""[{"routeid":"ICB164000101","routeno":"12"},{"routeid":"ICB164000202","routeno":"512"}]""")
        assertEquals("ICB164000202", service.parseTagoRouteId(body, "512"))
        assertNull(service.parseTagoRouteId(body, "9401"))
    }

    @Test
    fun `picks soonest arrtime for the resolved route`() {
        val body = tagoWrap("""[{"routeid":"ICB164000202","arrtime":540},{"routeid":"ICB164000202","arrtime":120},{"routeid":"OTHER","arrtime":30}]""")
        assertEquals(120, service.parseTagoArrivalSeconds(body, "ICB164000202"))
    }

    @Test
    fun `tago error body yields empty or null`() {
        val err = """<OpenAPI_ServiceResponse><cmmMsgHeader><returnAuthMsg>SERVICE_KEY_IS_NOT_REGISTERED_ERROR</returnAuthMsg></cmmMsgHeader></OpenAPI_ServiceResponse>"""
        assertEquals(emptyList<Any>(), service.parseTagoStops(err))
        assertNull(service.parseTagoArrivalSeconds(err, "X"))
    }
```

NOTE `routeno` can be numeric in real payloads (`"routeno":512`) — the parser must compare via `jsonPrimitive.content` (string form of either), as must `arrtime` handling use `intOrNull` on content.

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew compileTestKotlin`
Expected: FAIL — `parseTagoStops` etc. unresolved.

- [ ] **Step 3: Implement parsers, resolution cache, and fetch chain**

Add to `LiveTransitService` (companion gains the base URL; use the param casings Task 1 confirmed — the ones below are the documented defaults):

```kotlin
    companion object {
        private const val TAGO_BASE = "http://apis.data.go.kr/1613000"
        // ... existing constants
    }

    internal data class TagoStop(val cityCode: String, val nodeId: String, val nodeName: String)

    // ponytail: unbounded per-process cache; journeys are short-lived and stops don't move.
    private val tagoResolutionCache = ConcurrentHashMap<String, Optional<Pair<TagoStop, String>>>()

    private fun fetchTagoBusWait(
        journey: Journey,
        leg: Route,
    ): Int {
        val vehicle = leg.vehicles.firstOrNull() ?: return 0
        val cacheKey = "${journey.departureLocation.latitude},${journey.departureLocation.longitude},${vehicle.name}"
        val resolved =
            tagoResolutionCache.getOrPut(cacheKey) {
                Optional.ofNullable(resolveTagoStopAndRoute(journey, vehicle))
            }.orElse(null) ?: return 0
        val (stop, routeId) = resolved
        val body =
            fetchTago(
                "$TAGO_BASE/ArvlInfoInqireService/getSttnAcctoArvlPrearngeInfoList" +
                    "?serviceKey=${tago.apikey}&cityCode=${stop.cityCode}&nodeId=${stop.nodeId}&_type=json&numOfRows=50",
            ) ?: return 0
        val wait = parseTagoArrivalSeconds(body, routeId) ?: return 0
        return wait.coerceIn(0, MAX_WAIT_SECONDS)
    }

    private fun resolveTagoStopAndRoute(
        journey: Journey,
        vehicle: Vehicle,
    ): Pair<TagoStop, String>? {
        val stopsBody =
            fetchTago(
                "$TAGO_BASE/BusSttnInfoInqireService/getCrdntPrxmtSttnList" +
                    "?serviceKey=${tago.apikey}&gpsLati=${journey.departureLocation.latitude}" +
                    "&gpsLong=${journey.departureLocation.longitude}&_type=json&numOfRows=30",
            ) ?: return null
        val stops = parseTagoStops(stopsBody)
        // Prefer the stop whose name matches ODsay's boarding-stop name; else try each nearby stop.
        val ordered = stops.sortedByDescending { it.nodeName == vehicle.departure }
        for (stop in ordered) {
            val routesBody =
                fetchTago(
                    "$TAGO_BASE/BusRouteInfoInqireService/getSttnThrghRouteList" +
                        "?serviceKey=${tago.apikey}&cityCode=${stop.cityCode}&nodeid=${stop.nodeId}&_type=json&numOfRows=100",
                ) ?: continue
            val routeId = parseTagoRouteId(routesBody, vehicle.name) ?: continue
            return stop to routeId
        }
        return null
    }

    private fun fetchTago(url: String): String? =
        try {
            URL(url).openConnection().getInputStream().bufferedReader().readText()
        } catch (e: Exception) {
            log.warn("tago fetch failed url-path={}", url.substringBefore("?"), e)
            null
        }

    private fun tagoItems(body: String): List<JsonObject> =
        try {
            when (val item = Json.parseToJsonElement(body).jsonObject["response"]?.jsonObject?.get("body")?.jsonObject?.get("items")?.jsonObject?.get("item")) {
                is JsonArray -> item.map { it.jsonObject }
                is JsonObject -> listOf(item)
                else -> emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }

    internal fun parseTagoStops(body: String): List<TagoStop> =
        tagoItems(body).mapNotNull {
            val city = it["citycode"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val node = it["nodeid"]?.jsonPrimitive?.content ?: return@mapNotNull null
            TagoStop(city, node, it["nodenm"]?.jsonPrimitive?.content ?: "")
        }

    internal fun parseTagoRouteId(
        body: String,
        busNumber: String,
    ): String? = tagoItems(body).firstOrNull { it["routeno"]?.jsonPrimitive?.content == busNumber }?.get("routeid")?.jsonPrimitive?.content

    internal fun parseTagoArrivalSeconds(
        body: String,
        routeId: String,
    ): Int? =
        tagoItems(body).filter { it["routeid"]?.jsonPrimitive?.content == routeId }
            .mapNotNull { it["arrtime"]?.jsonPrimitive?.content?.toIntOrNull() }.filter { it > 0 }.minOrNull()
```

Extra imports: `org.f00.timetogo.navigator.Vehicle`, `java.util.Optional`, `java.util.concurrent.ConcurrentHashMap`. Apply the Task 1 finding on serviceKey form: if the stored key is the pre-encoded variant, interpolate verbatim (as above); if it's the decoded variant, wrap every interpolation in `URLEncoder.encode(tago.apikey, "UTF-8")`.

- [ ] **Step 4: Run all tests**

Run: `./gradlew test`
Expected: PASS — all journey + LiveTransitService + context tests.

- [ ] **Step 5: Live smoke check of the full chain (read-only)**

Write a throwaway `main`-less check NOT committed: temporarily run the three curls from Task 1 with a real Gangnam-area coordinate and a real bus number from the route-list response, confirming an `arrtime` comes back for the resolved `routeid`. (No code committed for this; it validates param casing end-to-end.)

- [ ] **Step 6: Commit**

```bash
git add src/main/kotlin/org/f00/timetogo/journey/LiveTransitService.kt src/test/kotlin/org/f00/timetogo/journey/LiveTransitServiceTest.kt
git commit -m "feat: live bus wait from TAGO stop/route/arrival chain"
```

---

### Task 5: Final verification + doc sync

**Files:**
- Modify: `CLAUDE.md` (repo `time-to-go-api`) — config section only.

**Interfaces:** none new.

- [ ] **Step 1: Full clean build**

Run: `./gradlew clean build`
Expected: BUILD SUCCESSFUL (compiles + all tests + ktlint).

- [ ] **Step 2: Update CLAUDE.md required-config list**

In the "Required local config" section, extend the required keys list with two lines mirroring the kakao/odsay entries:

```markdown
- `app.tago.apikey` — data.go.kr TAGO key (bus arrival lookups; `${TAGO_API_KEY:}`)
- `app.seoul.apikey` — Seoul open-data key (subway realtime arrivals; `${SEOUL_API_KEY:}`)
```

- [ ] **Step 3: Commit**

```bash
git add CLAUDE.md
git commit -m "docs: document TAGO and Seoul API config keys"
```

- [ ] **Step 4: Report to user**

Remind the user of the one thing only they can do: add `app.tago.apikey` / `app.seoul.apikey` to the CI/CD `APPLICATION` GitHub secret before any merge to `develop` (CI injects config solely from that secret). Do NOT push or open a PR.

---

## Self-Review Notes

- Spec coverage: first-leg wait model (user decision) → Task 2 contract; TAGO bus → Task 4; Seoul subway → Task 3; never-break-the-loop error policy → both fetch paths return 0 on failure; config/CI schema → Tasks 3 & 5.
- Known risk pinned to Task 1: TAGO param casing (`nodeid`/`nodeId`), key encoding variant, and Seoul coverage of TAGO data for Seoul-city buses. If Task 1 shows Seoul buses missing from TAGO, STOP and surface to the user (Seoul has a separate ws.bus.go.kr API — that would be a plan change, not an improvisation).
- Type consistency: `fetchFirstLegWaitSeconds(Journey, CandidateRoute): Int` is identical in Task 2 (definition), Task 2 tests, and Task 3's constructor changes; `TagoStop` fields used in Task 4 tests match the Task 4 data class.
