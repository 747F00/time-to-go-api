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
}
