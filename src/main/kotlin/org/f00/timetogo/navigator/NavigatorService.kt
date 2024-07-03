package org.f00.timetogo.navigator

import org.f00.timetogo.place.Place
import org.f00.timetogo.place.PlaceService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Service
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@Service
class NavigatorService
    @Autowired
    constructor(
        @Qualifier("pubtrans") private val pubtransService: MapService<LocalDateTime>,
        @Qualifier("bike") private val bikeService: MapService<Long>,
        private val placeService: PlaceService,
    ) {
        fun getArrivalTime(
            startPlace: Place,
            endPlace: Place,
            departureTime: LocalDateTime,
            trans: Trans,
        ): ArrivalTimeResult {
            when (trans) {
                Trans.PUBTRANS -> {
                    val startPlace =
                        placeService.getPlace(
                            startPlace.name,
                            startPlace.latitude.toString(),
                            startPlace.longitude.toString(),
                        )
                    val endPlace = placeService.getPlace(endPlace.name, endPlace.latitude.toString(), endPlace.longitude.toString())
                    val arrivalTime = pubtransService.getArrivalTime(startPlace, endPlace, departureTime)
                    return ArrivalTimeResult.PubtransArrivalTime(arrivalTime)
                }

                Trans.BIKE -> {
                    val startPlace =
                        placeService.getPlace(
                            startPlace.name,
                            startPlace.latitude.toString(),
                            startPlace.longitude.toString(),
                        )
                    val endPlace =
                        placeService.getPlace(
                            endPlace.name,
                            endPlace.latitude.toString(),
                            endPlace.longitude.toString(),
                        )
                    val duration = bikeService.getArrivalTime(startPlace, endPlace, departureTime)
                    return ArrivalTimeResult.BikeArrivalTime(duration)
                }

                else -> throw IllegalArgumentException("Invalid transportation type")
            }
        }

        fun getDepartureTime(
            startPlace: Place,
            endPlace: Place,
            targetArrivalTime: LocalDateTime,
            trans: Trans,
        ): LocalDateTime {
            val threshold = 600
            var cnt = 0
            var departureTime = LocalDateTime.now()
            when (trans) {
                Trans.PUBTRANS -> {
                    while (true) {
                        val estimatedArrivalTime = getArrivalTime(startPlace, endPlace, departureTime, trans)
                        val delta =
                            when (estimatedArrivalTime) {
                                is ArrivalTimeResult.PubtransArrivalTime -> {
                                    ChronoUnit.SECONDS.between(estimatedArrivalTime.arrivalTime, targetArrivalTime)
                                }

                                is ArrivalTimeResult.BikeArrivalTime -> {
                                    0L
                                }
                            }
                        cnt++
                        println("$departureTime 에 출발하면, $estimatedArrivalTime 에 도착하고, 목표 시간과 $delta 만큼 차이남")

                        if (delta in 1..<threshold) {
                            break
                        }
                        departureTime = departureTime.plusSeconds(delta)
                        if (cnt > 20 && delta > 0) {
                            break
                        }
                    }
                }

                Trans.BIKE -> {
                    val estimatedArrivalTime = getArrivalTime(startPlace, endPlace, departureTime, trans)
                    when (estimatedArrivalTime) {
                        is ArrivalTimeResult.BikeArrivalTime -> {
                            return targetArrivalTime.minusSeconds(estimatedArrivalTime.duration)
                        }

                        is ArrivalTimeResult.PubtransArrivalTime -> {
                            0L
                        }
                    }
                }

                else -> throw IllegalArgumentException("Invalid transportation type")
            }
            return departureTime
        }
    }
