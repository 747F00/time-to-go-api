package org.f00.timetogo.journey

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.f00.timetogo.config.SeoulProperties
import org.f00.timetogo.config.TagoProperties
import org.f00.timetogo.navigator.Route
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.net.URL
import java.net.URLEncoder

/**
 * Live "wait at the first boarding point" lookup (first-leg wait model).
 *
 * Delay = seconds until the next matching vehicle reaches the candidate's first
 * BUS/SUBWAY boarding stop; later legs contribute 0 because ODsay's totalTime
 * already includes average transfer waits. Bus countdowns come from the MOLIT
 * TAGO API, subway countdowns from the Seoul realtime-arrival API.
 */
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

    internal fun firstTransitLeg(candidate: CandidateRoute): Route? =
        candidate.routes.firstOrNull { it.type == "BUS" || it.type == "SUBWAY" }

    // ponytail: still stubbed; Task 4 wires the TAGO 3-call chain
    private fun fetchTagoBusWait(
        journey: Journey,
        leg: Route,
    ): Int = 0

    private fun fetchSeoulSubwayWait(leg: Route): Int {
        val station = leg.vehicles.firstOrNull()?.departure?.removeSuffix("역")?.takeIf { it.isNotBlank() } ?: return 0
        val body =
            try {
                val encoded = URLEncoder.encode(station, "UTF-8")
                val connection = URL("$SEOUL_ARRIVAL_URL/${seoul.apikey}/json/realtimeStationArrival/0/10/$encoded").openConnection()
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                connection.getInputStream().bufferedReader().readText()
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
    ): Int? {
        return try {
            val arrivals =
                Json.parseToJsonElement(body).jsonObject["realtimeArrivalList"]?.jsonArray
                    ?.map { it.jsonObject } ?: return null
            val subwayId = SUBWAY_IDS[lineName]
            val matching =
                if (subwayId == null) {
                    arrivals
                } else {
                    arrivals.filter { it["subwayId"]?.jsonPrimitive?.content == subwayId }
                }
            matching.mapNotNull { it["barvlDt"]?.jsonPrimitive?.content?.toIntOrNull() }.filter { it > 0 }.minOrNull()
        } catch (e: Exception) {
            log.warn("seoul subway arrival parse failed", e)
            null
        }
    }
}
