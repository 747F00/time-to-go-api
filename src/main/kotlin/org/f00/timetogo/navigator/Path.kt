package org.f00.timetogo.navigator

import java.time.LocalDateTime

data class Path(
    val departureTime: LocalDateTime,
    val duration: Int,
    val routes: List<Route>,
) {
}
