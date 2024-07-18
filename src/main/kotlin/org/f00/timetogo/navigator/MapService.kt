package org.f00.timetogo.navigator

import org.f00.timetogo.place.Place
import org.springframework.stereotype.Component
import java.time.LocalDateTime

@Component
interface MapService<T> {
    fun getArrivalTime(
        startPlace: Place,
        endPlace: Place,
        departureTime: LocalDateTime?,
    ): T

    fun getRoutes(
        startPlace: Place,
        endPlace: Place,
        departureTime: LocalDateTime?,
    ): Pair<List<Route>, Int>
}
