package org.f00.timetogo.navigator

import java.time.LocalDateTime

sealed class ArrivalTimeResult {
    data class PubtransArrivalTime(val arrivalTime: LocalDateTime) : ArrivalTimeResult()

    data class BikeArrivalTime(val duration: Long) : ArrivalTimeResult()
}
