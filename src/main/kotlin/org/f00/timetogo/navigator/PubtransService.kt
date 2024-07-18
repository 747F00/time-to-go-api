package org.f00.timetogo.navigator

import kotlinx.serialization.json.*
import org.f00.timetogo.config.ArrivalTimeProperties
import org.f00.timetogo.exception.CustomException
import org.f00.timetogo.place.Place
import org.f00.timetogo.place.USER_AGENT
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Service
import java.lang.Exception
import java.net.URL
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Service
@Qualifier("pubtrans")
class PubtransService
    @Autowired
    constructor(
        private val arrivalTime: ArrivalTimeProperties,
    ) : MapService<LocalDateTime> {
        override fun getArrivalTime(
            startPlace: Place,
            endPlace: Place,
            departureTime: LocalDateTime?,
        ): LocalDateTime {
            val urlString = arrivalTime.pubtrans
            val completeUrl =
                urlString.replace("{encodedStartPlace}", startPlace.toUtfString()).replace("{encodedEndPlace}", endPlace.toUtfString())
                    .replace("departureTimeFormatted", departureTime.toString())
            try {
                val response =
                    URL(completeUrl.toString()).openConnection().apply {
                        setRequestProperty("User-Agent", USER_AGENT)
                    }.getInputStream().bufferedReader().readText()
                val arrivalTime = response.split("\"arrivalTime\":")[1].split(",")[0].replace("\"", "")

                return LocalDateTime.parse(arrivalTime, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            } catch (e: Exception) {
                throw CustomException("계산에 실패했어요. 두 장소가 너무 가깝거나 멀면 계산하기 힘들어요. 올바른 장소를 입력했는지 확인해 주세요.")
            }
        }

        // 한번만 호출하기 위해서 url 요청
        override fun getRoutes(
            startPlace: Place,
            endPlace: Place,
            departureTime: LocalDateTime?,
        ): Pair<List<Route>, Int> {
            val urlString = arrivalTime.pubtrans
            val completeUrl =
                urlString.replace("{encodedStartPlace}", startPlace.toUtfString()).replace("{encodedEndPlace}", endPlace.toUtfString())
                    .replace("departureTimeFormatted", departureTime.toString())

            val response =
                URL(completeUrl).openConnection().apply {
                    setRequestProperty("User-Agent", USER_AGENT)
                }.getInputStream().bufferedReader().readText()
            try {
                val json = Json.parseToJsonElement(response)
                val paths = json.jsonObject["paths"]!!.jsonArray
                val firstPath = paths[0].jsonObject
                val duration = firstPath["duration"]!!.jsonPrimitive.int
                val legs = firstPath["legs"]!!.jsonArray

                val routes = mutableListOf<Route>()

                for (leg in legs) {
                    val steps = leg.jsonObject["steps"]!!.jsonArray

                    for (step in steps) {
                        val type = step.jsonObject["type"]!!.jsonPrimitive.content
                        val stepDuration = step.jsonObject["duration"]!!.jsonPrimitive.int

                        val vehicles = mutableListOf<Vehicle>()
                        val routeElements = step.jsonObject["routes"]?.jsonArray ?: continue

                        for (routeElement in routeElements) {
                            val routeObject = routeElement.jsonObject
                            val vehicleType = routeObject["type"]!!.jsonObject

                            val name = routeObject["longName"]!!.jsonPrimitive.content
                            val color = vehicleType["color"]!!.jsonPrimitive.content
                            val darkColor = vehicleType["darkColor"]!!.jsonPrimitive.content

                            val stations = step.jsonObject["stations"]?.jsonArray ?: continue
                            val departure = stations.getOrNull(0)?.jsonObject?.get("name")?.jsonPrimitive?.content ?: ""
                            val arrival = stations.getOrNull(stations.size - 1)?.jsonObject?.get("name")?.jsonPrimitive?.content ?: ""

                            vehicles.add(Vehicle(name, color, darkColor, departure, arrival))
                        }
                        routes.add(Route(type, stepDuration, vehicles))
                    }
                }
                return Pair(routes, duration)
            } catch (e: Exception) {
                throw CustomException("경로 파싱 에러")
            }
        }
    }
