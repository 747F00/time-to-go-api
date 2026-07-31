package org.f00.timetogo.journey

import org.f00.timetogo.navigator.Route
import org.springframework.stereotype.Service
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@Service
class JourneyMonitorService(
    private val liveTransitService: LiveTransitService,
) {
    /**
     * Tiered polling cadence relative to the current leave-by time:
     * - T-30 to T-10: every 2 minutes
     * - T-10 to T-3: every 1 minute
     * - T-3 to departure: every 30 seconds
     *
     * The 30-second scheduler calls this for every active journey and only
     * performs live recomputation when the cadence says it is time.
     */
    fun shouldPoll(
        journey: Journey,
        now: LocalDateTime,
    ): Boolean {
        val lastPolled = journey.lastPolledAt
        if (lastPolled == null || journey.leaveBy == null) return true

        val leaveBy = journey.leaveBy
        val secondsSinceLastPoll = ChronoUnit.SECONDS.between(lastPolled, now)
        val minutesUntilDeparture = ChronoUnit.MINUTES.between(now, leaveBy)

        return when {
            minutesUntilDeparture <= 0 -> true
            minutesUntilDeparture <= 3 -> secondsSinceLastPoll >= 30
            minutesUntilDeparture <= 10 -> secondsSinceLastPoll >= 60
            minutesUntilDeparture <= 30 -> secondsSinceLastPoll >= 120
            else -> false
        }
    }

    /**
     * Recomputes leave-by for every candidate from live transit delay data and
     * anchors on the candidate with the latest (i.e. safest) leave-by time.
     */
    fun tick(
        journey: Journey,
        now: LocalDateTime,
    ): Journey = tick(journey, now, liveTransitService::fetchDelaySeconds)

    private data class EvaluatedCandidate(
        val id: String,
        val leaveBy: LocalDateTime,
        val totalTravelTimeSeconds: Int,
        val liveDelaySeconds: Int,
    )

    // Visible for tests that want to supply a deterministic delay lookup.
    internal fun tick(
        journey: Journey,
        now: LocalDateTime,
        delayLookup: (Route) -> Int,
    ): Journey {
        if (journey.monitoringState != MonitoringState.ACTIVE) return journey
        if (!shouldPoll(journey, now)) return journey

        val evaluated =
            journey.candidateRoutes.map { candidate ->
                val liveDelaySeconds = candidate.routes.sumOf { delayLookup(it) }
                val bufferSeconds = journey.destinationBufferMinutes * 60 + journey.firstFloorEgressMinutes * 60
                val totalTravelTimeSeconds = candidate.baseDurationSeconds + liveDelaySeconds + bufferSeconds
                val leaveBy = journey.arrivalDeadline.minusSeconds(totalTravelTimeSeconds.toLong())
                EvaluatedCandidate(candidate.id, leaveBy, totalTravelTimeSeconds, liveDelaySeconds)
            }

        val best = evaluated.maxByOrNull { it.leaveBy } ?: return journey.copy(lastPolledAt = now)
        val completed = !now.isBefore(best.leaveBy)

        return journey.copy(
            selectedRouteId = best.id,
            leaveBy = best.leaveBy,
            lastPolledAt = now,
            lastLiveDelaySeconds = best.liveDelaySeconds,
            monitoringState = if (completed) MonitoringState.COMPLETED else MonitoringState.ACTIVE,
        )
    }
}
