package org.f00.timetogo.navigator

import org.f00.timetogo.exception.CustomException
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
            transportation: Transportation,
        ): ArrivalTimeResult {
            when (transportation) {
                Transportation.PUBTRANS -> {
                    val startPlace =
                        placeService.getPlace(
                            startPlace.name,
                            startPlace.longitude.toString(),
                            startPlace.latitude.toString(),
                        )
                    val endPlace =
                        placeService.getPlace(
                            endPlace.name,
                            endPlace.longitude.toString(),
                            endPlace.latitude.toString(),
                        )
                    val arrivalTime = pubtransService.getArrivalTime(startPlace, endPlace, departureTime)
                    return ArrivalTimeResult.PubtransArrivalTime(arrivalTime)
                }

                Transportation.BIKE -> {
                    val startPlace =
                        placeService.getPlace(
                            startPlace.name,
                            startPlace.longitude.toString(),
                            startPlace.latitude.toString(),
                        )
                    val endPlace =
                        placeService.getPlace(
                            endPlace.name,
                            endPlace.longitude.toString(),
                            endPlace.latitude.toString(),
                        )
                    val duration = bikeService.getArrivalTime(startPlace, endPlace, departureTime)
                    return ArrivalTimeResult.BikeArrivalTime(duration)
                }

                else -> throw CustomException("계산에 실패했어요. 두 장소가 너무 가깝거나 멀면 계산하기 힘들어요. 올바른 장소를 입력했는지 확인해 주세요.")
            }
        }

        fun getDepartureTime(
            startPlace: Place,
            endPlace: Place,
            targetArrivalTime: LocalDateTime,
            transportation: Transportation,
        ): LocalDateTime {
            val threshold = 600
            var cnt = 0
            var departureTime = LocalDateTime.now()
            when (transportation) {
                Transportation.PUBTRANS -> {
                    while (true) {
                        val estimatedArrivalTime = getArrivalTime(startPlace, endPlace, departureTime, transportation)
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

                Transportation.BIKE -> {
                    val estimatedArrivalTime = getArrivalTime(startPlace, endPlace, departureTime, transportation)
                    when (estimatedArrivalTime) {
                        is ArrivalTimeResult.BikeArrivalTime -> {
                            return targetArrivalTime.minusSeconds(estimatedArrivalTime.duration)
                        }

                        is ArrivalTimeResult.PubtransArrivalTime -> {
                            0L
                        }
                    }
                }

                else -> throw CustomException("계산에 실패했어요. 두 장소가 너무 가깝거나 멀면 계산하기 힘들어요. 올바른 장소를 입력했는지 확인해 주세요.")
            }
            return departureTime
        }

        fun getPath(
            startPlace: Place,
            endPlace: Place,
            departureTime: LocalDateTime,
        ): Path {
            val startPlace =
                placeService.getPlace(
                    startPlace.name,
                    startPlace.longitude.toString(),
                    startPlace.latitude.toString(),
                )
            val endPlace =
                placeService.getPlace(
                    endPlace.name,
                    endPlace.longitude.toString(),
                    endPlace.latitude.toString(),
                )
            val routes =
                pubtransService.getRoutes(
                    startPlace,
                    endPlace,
                    departureTime,
                )
            val firstRoute = routes.first.firstOrNull() ?: throw CustomException("대중교통 경로를 찾을 수 없어요.")
            return Path(
                departureTime,
                routes.second,
                routes.first,
            )
        }
    }
