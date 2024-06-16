package org.f00.timetogo.place

import org.f00.timetogo.bike.BikeService
import org.f00.timetogo.pubtrans.PubtransService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

const val USER_AGENT: String =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36"

@Service
class PlaceService
    @Autowired
    constructor(
        private val pubtransService: PubtransService,
        private val bikeService: BikeService,
    ) {
        fun getPubtransArrivalTime(
            startPlace: Place,
            endPlace: Place,
            departureTime: LocalDateTime,
            trans: String,
        ): ArrivalTimeResult {
            val departureTimeFormatted = departureTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            when (trans) {
                "pubtrans" -> {
                    val startPlace =
                        pubtransService.getPlace(
                            startPlace.name,
                            startPlace.latitude.toString(),
                            startPlace.longitude.toString(),
                        )
                    val endPlace = pubtransService.getPlace(endPlace.name, endPlace.latitude.toString(), endPlace.longitude.toString())

                    val encodedStartPlace = URLEncoder.encode(startPlace.toString(), "UTF-8")
                    val encodedEndPlace = URLEncoder.encode(endPlace.toString(), "UTF-8")
                    val arrivalTime = pubtransService.getPubtransArrivalTime(encodedStartPlace, encodedEndPlace, departureTimeFormatted)
                    return ArrivalTimeResult.PubtransArrivalTime(arrivalTime)
                }
                "bike" -> {
                    val startPlace =
                        bikeService.getPlace(
                            startPlace.name,
                            startPlace.latitude.toString(),
                            startPlace.longitude.toString(),
                        )
                    val endPlace = bikeService.getPlace(endPlace.name, endPlace.latitude.toString(), endPlace.longitude.toString())

                    val encodedStartPlace = URLEncoder.encode(URLEncoder.encode(startPlace.toString(), "UTF-8"), "UTF-8")
                    val encodedEndPlace = URLEncoder.encode(URLEncoder.encode(endPlace.toString(), "UTF-8"), "UTF-8")
                    val duration = bikeService.getBikeArrivalTime(encodedStartPlace, encodedEndPlace)
                    return ArrivalTimeResult.BikeArrivalTime(duration)
                }
                else -> throw IllegalArgumentException("Invalid transportation type")
            }
        }

        fun getDepartureTime(
            startPubtransPlace: Place,
            endPubtransPlace: Place,
            targetArrivalTime: LocalDateTime,
            trans: String,
        ): LocalDateTime {
            val threshold = 600
            var cnt = 0
            var departureTime = LocalDateTime.now()
            when (trans) {
                "pubtrans" -> {
                    while (true) {
                        val estimatedArrivalTime = getPubtransArrivalTime(startPubtransPlace, endPubtransPlace, departureTime, trans)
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

                "bike" -> {
                    val estimatedArrivalTime = getPubtransArrivalTime(startPubtransPlace, endPubtransPlace, departureTime, trans)
                    val delta =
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
