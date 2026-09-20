package org.f00.timetogo.journey

import org.f00.timetogo.config.SeoulProperties
import org.f00.timetogo.config.TagoProperties
import org.f00.timetogo.navigator.Route
import org.f00.timetogo.place.Place
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class JourneySchedulerTest {
    private class RecordingPushSender : PushNotificationSender {
        val departureAlerts = mutableListOf<Journey>()
        val bufferAlerts = mutableListOf<Pair<Journey, Int>>()
        val routeChangeAlerts = mutableListOf<Triple<Journey, String?, String>>()

        override fun sendDepartureAlert(journey: Journey) {
            departureAlerts += journey
        }

        override fun sendBufferConsumedAlert(
            journey: Journey,
            consumedSeconds: Int,
        ) {
            bufferAlerts += journey to consumedSeconds
        }

        override fun sendRouteChangeAlert(
            journey: Journey,
            previousRouteId: String?,
            newRouteId: String,
        ) {
            routeChangeAlerts += Triple(journey, previousRouteId, newRouteId)
        }
    }

    private class FixedDelayLiveTransitService(private val delaysByType: Map<String, Int>) :
        LiveTransitService(SeoulProperties().apply { apikey = "k" }, TagoProperties().apply { apikey = "k" }) {
        override fun fetchFirstLegWaitSeconds(
            journey: Journey,
            candidate: CandidateRoute,
        ): Int = firstTransitLeg(candidate)?.let { delaysByType[it.type] } ?: 0
    }

    private fun place(name: String) = Place(127.0, 37.0, "id-$name", name, "addr-$name")

    private fun journey(
        candidates: List<CandidateRoute>,
        arrivalDeadline: LocalDateTime,
        notificationLeadTimeMinutes: Int = 10,
    ) = Journey(
        id = "j1",
        deviceId = "d1",
        deviceToken = "token-1",
        arrivalDeadline = arrivalDeadline,
        destination = place("office"),
        departureLocation = place("home"),
        destinationBufferMinutes = 5,
        firstFloorEgressMinutes = 2,
        candidateRoutes = candidates,
        notificationLeadTimeMinutes = notificationLeadTimeMinutes,
        arrivalNotificationThresholdMinutes = 3,
    )

    @Test
    fun `sends a buffer-consumed alert the first time a live delay appears`() {
        val push = RecordingPushSender()
        val liveTransit = FixedDelayLiveTransitService(mapOf("BUS" to 180))
        val repository = JourneyRepository()
        val scheduler = JourneyScheduler(JourneyMonitorService(liveTransit), repository, push)
        val arrival = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val j = journey(listOf(CandidateRoute("only", listOf(Route("BUS", 600, emptyList())), 600)), arrival)
        // tickOne's CAS write expects `before` to already be the stored value, matching
        // the real path where it comes from repository.findActive().
        repository.save(j)

        val afterFirst = scheduler.tickOne(j, arrival.minusMinutes(60))
        assertEquals(1, push.bufferAlerts.size)
        assertEquals(180, push.bufferAlerts.first().second)

        scheduler.tickOne(afterFirst, arrival.minusMinutes(58))
        assertEquals(1, push.bufferAlerts.size)
    }

    @Test
    fun `sends a route-change alert when the leaves-latest candidate flips`() {
        val push = RecordingPushSender()
        // Delay the currently-fastest route so the other candidate becomes leaves-latest.
        val liveTransit = FixedDelayLiveTransitService(mapOf("SUBWAY" to 900))
        val repository = JourneyRepository()
        val scheduler = JourneyScheduler(JourneyMonitorService(liveTransit), repository, push)
        val arrival = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val j =
            journey(
                listOf(
                    CandidateRoute("fast", listOf(Route("SUBWAY", 600, emptyList())), 600),
                    CandidateRoute("slow", listOf(Route("BUS", 900, emptyList())), 900),
                ),
                arrival,
            )
        repository.save(j)

        val after = scheduler.tickOne(j, arrival.minusMinutes(60))

        assertEquals("slow", after.selectedRouteId)
        assertEquals(1, push.routeChangeAlerts.size)
        assertEquals(Triple(after, null as String?, "slow"), push.routeChangeAlerts.first())
    }

    @Test
    fun `sends the departure alert exactly once when within the lead time`() {
        val push = RecordingPushSender()
        val liveTransit = FixedDelayLiveTransitService(emptyMap())
        val repository = JourneyRepository()
        val scheduler = JourneyScheduler(JourneyMonitorService(liveTransit), repository, push)
        val arrival = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val j =
            journey(
                listOf(CandidateRoute("only", listOf(Route("BUS", 600, emptyList())), 600)),
                arrival,
                notificationLeadTimeMinutes = 10,
            )
        repository.save(j)
        // 600s route + 5min buffer + 2min egress = 1020s -> leaveBy 08:43:00
        val leaveBy = LocalDateTime.of(2026, 6, 23, 8, 43, 0)

        val after = scheduler.tickOne(j, leaveBy.minusMinutes(5))
        assertTrue(after.departureAlertSent)
        assertEquals(1, push.departureAlerts.size)

        scheduler.tickOne(after, leaveBy.minusMinutes(3))
        assertEquals(1, push.departureAlerts.size)
    }
}
