package org.f00.timetogo.journey

import org.springframework.stereotype.Repository
import java.util.concurrent.ConcurrentHashMap

@Repository
class JourneyRepository {
    private val store = ConcurrentHashMap<String, Journey>()

    fun save(journey: Journey): Journey {
        store[journey.id] = journey
        return journey
    }

    fun findById(id: String): Journey? = store[id]

    fun findActive(): List<Journey> = store.values.filter { it.monitoringState == MonitoringState.ACTIVE }

    fun findActiveByDeviceId(deviceId: String): Journey? =
        store.values.firstOrNull { it.deviceId == deviceId && it.monitoringState == MonitoringState.ACTIVE }

    fun delete(id: String) {
        store.remove(id)
    }

    // ponytail: coarse lock over the whole store. This repo is in-memory, holds a
    // handful of entries, and is written at most once per 30s tick per journey — a
    // synchronized block costs nothing here and is honest about the invariant.
    fun createForDevice(journey: Journey): Journey? =
        synchronized(store) {
            if (findActiveByDeviceId(journey.deviceId) != null) {
                null
            } else {
                save(journey)
            }
        }

    // Atomic compare-and-set: the write only lands if the stored value is still
    // exactly `expected` (data class -> structural equals). Backs the scheduler's
    // read-tick-write cycle so a concurrent cancel can't be clobbered by a stale tick.
    fun saveIfUnchanged(
        expected: Journey,
        updated: Journey,
    ): Boolean = store.replace(updated.id, expected, updated)
}
