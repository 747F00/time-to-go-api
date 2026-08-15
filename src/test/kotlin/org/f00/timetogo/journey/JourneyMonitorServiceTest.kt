package org.f00.timetogo.journey

import org.f00.timetogo.config.SeoulProperties
import org.f00.timetogo.config.TagoProperties
import org.f00.timetogo.navigator.Route
import org.f00.timetogo.place.Place
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class JourneyMonitorServiceTest {
    private val liveTransitService = LiveTransitService(SeoulProperties().apply { apikey = "k" }, TagoProperties().apply { apikey = "k" })
    private val monitor = JourneyMonitorService(liveTransitService)

    private fun place(name: String) = Place(127.0, 37.0, "id-$name", name, "addr-$name")

    private fun journey(
        leaveBy: LocalDateTime? = null,
        lastPolledAt: LocalDateTime? = null,
        state: MonitoringState = MonitoringState.ACTIVE,
        candidates: List<CandidateRoute> = defaultCandidates(),
        arrivalDeadline: LocalDateTime = LocalDateTime.of(2026, 6, 23, 9, 0, 0),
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
        notificationLeadTimeMinutes = 10,
        arrivalNotificationThresholdMinutes = 3,
        monitoringState = state,
        leaveBy = leaveBy,
        lastPolledAt = lastPolledAt,
    )

    private fun defaultCandidates() =
        listOf(
            CandidateRoute(
                id = "fast",
                routes = listOf(Route("SUBWAY", 600, emptyList())),
                baseDurationSeconds = 600,
            ),
            CandidateRoute(
                id = "slow",
                routes = listOf(Route("BUS", 900, emptyList())),
                baseDurationSeconds = 900,
            ),
        )

    @Test
    fun `first poll always runs to compute leave-by`() {
        val now = LocalDateTime.of(2026, 6, 23, 8, 0, 0)
        val journey = journey(lastPolledAt = null, leaveBy = null)

        assertTrue(monitor.shouldPoll(journey, now))
    }

    @Test
    fun `polls every 2 minutes between T-30 and T-10`() {
        val leaveBy = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val lastPolled = leaveBy.minusMinutes(20)

        assertFalse(monitor.shouldPoll(journey(leaveBy = leaveBy, lastPolledAt = lastPolled), lastPolled.plusSeconds(119)))
        assertTrue(monitor.shouldPoll(journey(leaveBy = leaveBy, lastPolledAt = lastPolled), lastPolled.plusSeconds(120)))
    }

    @Test
    fun `polls every 1 minute between T-10 and T-3`() {
        val leaveBy = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val lastPolled = leaveBy.minusMinutes(5)

        assertFalse(monitor.shouldPoll(journey(leaveBy = leaveBy, lastPolledAt = lastPolled), lastPolled.plusSeconds(59)))
        assertTrue(monitor.shouldPoll(journey(leaveBy = leaveBy, lastPolledAt = lastPolled), lastPolled.plusSeconds(60)))
    }

    @Test
    fun `polls every 30 seconds between T-3 and departure`() {
        val leaveBy = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val lastPolled = leaveBy.minusMinutes(2)

        assertFalse(monitor.shouldPoll(journey(leaveBy = leaveBy, lastPolledAt = lastPolled), lastPolled.plusSeconds(29)))
        assertTrue(monitor.shouldPoll(journey(leaveBy = leaveBy, lastPolledAt = lastPolled), lastPolled.plusSeconds(30)))
    }

    @Test
    fun `does not poll beyond T-30 once leave-by is known`() {
        val leaveBy = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val lastPolled = leaveBy.minusMinutes(40)

        assertFalse(monitor.shouldPoll(journey(leaveBy = leaveBy, lastPolledAt = lastPolled), lastPolled.plusMinutes(5)))
    }

    @Test
    fun `anchors on the candidate with the latest leave-by`() {
        val arrival = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val now = arrival.minusMinutes(60)
        val journey =
            journey(
                arrivalDeadline = arrival,
                candidates =
                    listOf(
                        CandidateRoute("short", listOf(Route("SUBWAY", 600, emptyList())), 600),
                        CandidateRoute("long", listOf(Route("BUS", 1200, emptyList())), 1200),
                    ),
            )

        val updated = monitor.tick(journey, now) { 0 }

        assertEquals("short", updated.selectedRouteId)
        // 600s route + 5min buffer + 2min egress = 600 + 420 = 1020s -> leaveBy 08:43:00
        assertEquals(LocalDateTime.of(2026, 6, 23, 8, 43, 0), updated.leaveBy)
    }

    @Test
    fun `adds live delay to total travel time`() {
        val arrival = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val now = arrival.minusMinutes(60)
        val journey =
            journey(
                arrivalDeadline = arrival,
                candidates = listOf(CandidateRoute("only", listOf(Route("BUS", 600, emptyList())), 600)),
            )

        val updated = monitor.tick(journey, now) { if (it.id == "only") 180 else 0 }

        // 600 + 180 delay + 420 buffer/egress = 1200s -> leaveBy 08:40:00
        assertEquals(LocalDateTime.of(2026, 6, 23, 8, 40, 0), updated.leaveBy)
    }

    @Test
    fun `completes journey when departure time is reached`() {
        val arrival = LocalDateTime.of(2026, 6, 23, 9, 7, 0)
        val leaveBy = arrival.minusMinutes(17)
        val journey = journey(arrivalDeadline = arrival, leaveBy = leaveBy, lastPolledAt = leaveBy.minusMinutes(5))

        val updated = monitor.tick(journey, leaveBy) { 0 }

        assertEquals(MonitoringState.COMPLETED, updated.monitoringState)
        assertEquals(leaveBy, updated.leaveBy)
    }

    @Test
    fun `leaves non-active journeys untouched`() {
        val now = LocalDateTime.now()
        val completed = journey(state = MonitoringState.COMPLETED)

        val updated = monitor.tick(completed, now) { 0 }

        assertEquals(completed, updated)
        assertNull(updated.leaveBy)
    }
}
