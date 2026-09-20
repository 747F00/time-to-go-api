package org.f00.timetogo.journey

import org.f00.timetogo.navigator.Route
import org.f00.timetogo.place.Place
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class JourneyRepositoryTest {
    private val repository = JourneyRepository()

    private fun place(name: String) = Place(127.0, 37.0, "id-$name", name, "addr-$name")

    private fun journey(
        id: String,
        deviceId: String,
        state: MonitoringState = MonitoringState.ACTIVE,
    ) = Journey(
        id = id,
        deviceId = deviceId,
        deviceToken = "token-$deviceId",
        arrivalDeadline = LocalDateTime.of(2026, 6, 23, 9, 0, 0),
        destination = place("office"),
        departureLocation = place("home"),
        destinationBufferMinutes = 5,
        firstFloorEgressMinutes = 2,
        candidateRoutes = listOf(CandidateRoute("only", listOf(Route("BUS", 600, emptyList())), 600)),
        notificationLeadTimeMinutes = 10,
        arrivalNotificationThresholdMinutes = 3,
        monitoringState = state,
    )

    @Test
    fun `finds the active journey belonging to a device`() {
        repository.save(journey("j1", "d1"))
        repository.save(journey("j2", "d2"))

        assertEquals("j1", repository.findActiveByDeviceId("d1")?.id)
        assertEquals("j2", repository.findActiveByDeviceId("d2")?.id)
    }

    @Test
    fun `ignores journeys that are no longer active`() {
        repository.save(journey("done", "d1", MonitoringState.COMPLETED))
        repository.save(journey("gone", "d1", MonitoringState.CANCELLED))

        assertNull(repository.findActiveByDeviceId("d1"))
    }

    @Test
    fun `returns null for a device with no journeys`() {
        assertNull(repository.findActiveByDeviceId("unknown-device"))
    }

    @Test
    fun `createForDevice stores the journey when the device has no active journey`() {
        val j = journey("j1", "d1")

        assertEquals(j, repository.createForDevice(j))
        assertEquals(j, repository.findById("j1"))
    }

    @Test
    fun `createForDevice returns null and stores nothing when the device already has an active journey`() {
        repository.createForDevice(journey("j1", "d1"))
        val second = journey("j2", "d1")

        assertNull(repository.createForDevice(second))
        assertNull(repository.findById("j2"))
    }

    @Test
    fun `createForDevice succeeds when the device's previous journey is cancelled or completed`() {
        repository.save(journey("old-cancelled", "d1", MonitoringState.CANCELLED))
        repository.save(journey("old-completed", "d2", MonitoringState.COMPLETED))

        val next1 = journey("new1", "d1")
        val next2 = journey("new2", "d2")
        assertEquals(next1, repository.createForDevice(next1))
        assertEquals(next2, repository.createForDevice(next2))
    }

    @Test
    fun `saveIfUnchanged writes and returns true when nothing changed since expected was read`() {
        val active = journey("j1", "d1")
        repository.save(active)

        val ticked = active.copy(lastLiveDelaySeconds = 42)
        assertTrue(repository.saveIfUnchanged(active, ticked))
        assertEquals(ticked, repository.findById("j1"))
    }

    @Test
    fun `saveIfUnchanged rejects a stale write and does not resurrect a cancelled journey`() {
        val active = journey("j1", "d1")
        repository.save(active)

        // Simulates a DELETE landing between the scheduler's read and its blind write.
        val cancelled = active.copy(monitoringState = MonitoringState.CANCELLED)
        repository.save(cancelled)

        val staleTicked = active.copy(lastLiveDelaySeconds = 42)
        assertFalse(repository.saveIfUnchanged(active, staleTicked))
        assertEquals(cancelled, repository.findById("j1"))
    }
}
