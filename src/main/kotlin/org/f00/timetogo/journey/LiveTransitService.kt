package org.f00.timetogo.journey

import org.f00.timetogo.navigator.Route
import org.springframework.stereotype.Service

/**
 * Returns the current live delay (in seconds) for a transit leg.
 *
 * Bus delays are fetched from the MOLIT TAGO API; subway delays come from the
 * data.go.kr Seoul real-time train-location API. Until those HTTP integrations
 * are wired, both sources return zero delay so the monitoring loop can still be
 * tested end-to-end.
 */
@Service
open class LiveTransitService {
    open fun fetchDelaySeconds(route: Route): Int =
        when (route.type) {
            "BUS" -> fetchTagoBusDelay(route)
            "SUBWAY" -> fetchSeoulSubwayDelay(route)
            else -> 0
        }

    // ponytail: stubbed TAGO bus integration; replace with REST call when API key/endpoint land
    private fun fetchTagoBusDelay(route: Route): Int = 0

    // ponytail: stubbed data.go.kr subway integration; replace with REST call when API key/endpoint land
    private fun fetchSeoulSubwayDelay(route: Route): Int = 0
}
