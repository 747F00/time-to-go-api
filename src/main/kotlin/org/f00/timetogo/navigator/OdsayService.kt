package org.f00.timetogo.navigator

import kotlinx.serialization.json.*
import org.f00.timetogo.config.OdsayProperties
import org.f00.timetogo.exception.CustomException
import org.f00.timetogo.place.Place
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.lang.Exception
import java.net.URL
import java.net.URLEncoder

/**
 * Calls ODsay's `searchPubTransPathT` once and exposes both the total trip time and the
 * route breakdown, so a single ODsay call (quota: 1,000/day) serves an entire request.
 *
 * ODsay routes between coordinates only and takes no departure/arrival time — it returns a
 * static `totalTime` in minutes. Times here are converted to **seconds** to match the units
 * the API previously returned.
 */
@Service
class OdsayService
    @Autowired
    constructor(
        private val odsay: OdsayProperties,
    ) {
        companion object {
            private const val PATH_SEARCH_URL = "https://api.odsay.com/v1/api/searchPubTransPathT"
            private const val TRAFFIC_SUBWAY = 1
            private const val TRAFFIC_BUS = 2
            private const val TRAFFIC_WALK = 3
        }

        data class TransitResult(
            val totalTimeSeconds: Int,
            val routes: List<Route>,
        )

        fun search(
            startPlace: Place,
            endPlace: Place,
        ): TransitResult {
            val apiKey = URLEncoder.encode(odsay.apikey, "UTF-8")
            val url =
                "$PATH_SEARCH_URL?SX=${startPlace.longitude}&SY=${startPlace.latitude}" +
                    "&EX=${endPlace.longitude}&EY=${endPlace.latitude}&apiKey=$apiKey"

            val response =
                try {
                    URL(url).openConnection().getInputStream().bufferedReader().readText()
                } catch (e: Exception) {
                    throw CustomException("대중교통 경로 계산에 실패했어요. 잠시 후 다시 시도해 주세요.")
                }

            try {
                val json = Json.parseToJsonElement(response).jsonObject
                if (json["error"] != null) {
                    throw CustomException("대중교통 경로를 찾을 수 없어요. 올바른 장소를 입력했는지 확인해 주세요.")
                }
                val result =
                    json["result"]?.jsonObject
                        ?: throw CustomException("대중교통 경로를 찾을 수 없어요.")
                val path =
                    result["path"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?: throw CustomException("대중교통 경로를 찾을 수 없어요.")
                val info = path["info"]!!.jsonObject
                val totalTimeMinutes = info["totalTime"]!!.jsonPrimitive.int

                val routes = path["subPath"]!!.jsonArray.map { parseSubPath(it.jsonObject) }
                return TransitResult(totalTimeMinutes * 60, routes)
            } catch (e: CustomException) {
                throw e
            } catch (e: Exception) {
                throw CustomException("경로 파싱 에러")
            }
        }

        private fun parseSubPath(subPath: JsonObject): Route {
            val trafficType = subPath["trafficType"]!!.jsonPrimitive.int
            val sectionTimeMinutes = subPath["sectionTime"]?.jsonPrimitive?.intOrNull ?: 0

            val type =
                when (trafficType) {
                    TRAFFIC_SUBWAY -> "SUBWAY"
                    TRAFFIC_BUS -> "BUS"
                    TRAFFIC_WALK -> "WALKING"
                    else -> "ETC"
                }

            val vehicles = mutableListOf<Vehicle>()
            if (trafficType != TRAFFIC_WALK) {
                val startName = subPath["startName"]?.jsonPrimitive?.content ?: ""
                val endName = subPath["endName"]?.jsonPrimitive?.content ?: ""
                val lane = subPath["lane"]?.jsonArray?.firstOrNull()?.jsonObject
                val name =
                    when (trafficType) {
                        TRAFFIC_SUBWAY -> lane?.get("name")?.jsonPrimitive?.content ?: type
                        TRAFFIC_BUS -> lane?.get("busNo")?.jsonPrimitive?.content ?: type
                        else -> type
                    }
                val color =
                    when (trafficType) {
                        TRAFFIC_SUBWAY -> TransitColors.forSubway(lane?.get("subwayCode")?.jsonPrimitive?.intOrNull)
                        TRAFFIC_BUS -> TransitColors.forBus(lane?.get("type")?.jsonPrimitive?.intOrNull)
                        else -> "#A0A0A0"
                    }
                vehicles.add(Vehicle(name, color, color, startName, endName))
            }

            return Route(type, sectionTimeMinutes * 60, vehicles)
        }
    }
