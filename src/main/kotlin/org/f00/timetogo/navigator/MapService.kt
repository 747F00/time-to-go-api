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
}
