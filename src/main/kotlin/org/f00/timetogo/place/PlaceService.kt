package org.f00.timetogo.place

import com.google.gson.JsonParser
import org.f00.timetogo.config.KakaoProperties
import org.f00.timetogo.exception.CustomException
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.lang.Exception
import java.net.URL
import java.net.URLEncoder

const val KAKAO_SEARCH_URL = "https://dapi.kakao.com/v2/local/search/keyword.json"

@Service
class PlaceService
    @Autowired
    constructor(
        private val kakao: KakaoProperties,
    ) {
        fun getPlace(
            placeName: String,
            long: String?,
            lat: String?,
        ): Place {
            return getPlaces(placeName, long, lat).firstOrNull()
                ?: throw CustomException("장소를 찾을 수 없어요. 올바른 장소를 입력했는지 확인해 주세요.")
        }

        fun getPlaces(
            placeName: String,
            long: String?,
            lat: String?,
        ): List<Place> {
            val query = URLEncoder.encode(placeName, "UTF-8")
            val hasCoord = !long.isNullOrBlank() && !lat.isNullOrBlank() && long != "null" && lat != "null"
            val coordParams = if (hasCoord) "&x=$long&y=$lat&radius=20000&sort=distance" else ""
            val completeUrl = "$KAKAO_SEARCH_URL?query=$query$coordParams"

            val response =
                try {
                    URL(completeUrl).openConnection().apply {
                        setRequestProperty("Authorization", "KakaoAK ${kakao.apikey}")
                    }.getInputStream().bufferedReader().readText()
                } catch (e: Exception) {
                    throw CustomException("장소 검색에 실패했어요. 잠시 후 다시 시도해 주세요.")
                }

            try {
                val documents = JsonParser.parseString(response).asJsonObject.getAsJsonArray("documents")
                return documents.map {
                    val doc = it.asJsonObject
                    val road = doc["road_address_name"]?.asString
                    val address = if (!road.isNullOrBlank()) road else doc["address_name"].asString
                    Place(
                        doc["x"].asString.toDouble(),
                        doc["y"].asString.toDouble(),
                        doc["id"].asString,
                        doc["place_name"].asString,
                        address,
                    )
                }
            } catch (e: Exception) {
                throw CustomException("장소를 찾을 수 없어요. 올바른 장소를 입력했는지 확인해 주세요.")
            }
        }
    }
