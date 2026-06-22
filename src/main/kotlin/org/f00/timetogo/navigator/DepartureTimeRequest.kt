package org.f00.timetogo.navigator

import org.f00.timetogo.place.PlaceInput
import java.time.LocalDateTime

data class DepartureTimeRequest(
    val departure: PlaceInput,
    val arrival: PlaceInput,
    val arrivalTime: LocalDateTime,
    val transportation: Transportation,
)
