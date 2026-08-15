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

    internal fun firstTransitLeg(candidate: CandidateRoute): Route? =
        candidate.routes.firstOrNull { it.type == "BUS" || it.type == "SUBWAY" }

    // ponytail: still stubbed; Task 4 wires the TAGO 3-call chain
    private fun fetchTagoBusWait(
        journey: Journey,
        leg: Route,
    ): Int = 0

    // ponytail: still stubbed; Task 3 wires the Seoul realtime-arrival call
    private fun fetchSeoulSubwayWait(leg: Route): Int = 0
}
