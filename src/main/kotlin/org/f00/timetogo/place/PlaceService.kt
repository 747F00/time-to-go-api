package org.f00.timetogo.place

import com.google.gson.JsonParser
import org.f00.timetogo.config.PlaceUrlProperties
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.net.URL
import java.net.URLEncoder

const val USER_AGENT: String =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36"

@Service
class PlaceService
    @Autowired
    constructor(
        private val placeUrl: PlaceUrlProperties,
    ) {
        fun getPlace(
            placeName: String,
            long: String?,
            lat: String?,
        ): Place {
            val placeName = URLEncoder.encode(placeName, "UTF-8")
            val searchCoord = if (!long.isNullOrBlank() && !lat.isNullOrBlank() && long != "null" && lat != "null") "$long%3B$lat" else ""
            var urlString = placeUrl.placeName.replace("{placeName}", placeName)

            val completeUrl = if (!searchCoord.isNullOrBlank()) "$urlString$searchCoord&boundary=" else urlString + "&boundary="
            val response =
                URL(completeUrl.toString()).openConnection().apply {
                    setRequestProperty("User-Agent", USER_AGENT)
                }.getInputStream().bufferedReader().readText()
            val json = JsonParser.parseString(response).asJsonObject
            val place = json.getAsJsonObject("result").getAsJsonObject("place").getAsJsonArray("list")[0].asJsonObject
            return Place(
                place["x"].asDouble,
                place["y"].asDouble,
                place["id"].asString,
                place["name"].asString,
                place["address"].asString,
            )
        }

        fun getPlaces(
            placeName: String,
            long: String?,
            lat: String?,
        ): List<Place> {
            val placeName = URLEncoder.encode(placeName, "UTF-8")
            val searchCoord = if (!long.isNullOrBlank() && !lat.isNullOrBlank() && long != "null" && lat != "null") "$long%3B$lat" else ""
            var urlString = placeUrl.placeName.replace("{placeName}", placeName)

            val completeUrl = if (!searchCoord.isNullOrBlank()) "$urlString$searchCoord&boundary=" else urlString + "&boundary="
            val response =
                URL(completeUrl.toString()).openConnection().apply {
                    setRequestProperty("User-Agent", USER_AGENT)
                }.getInputStream().bufferedReader().readText()
            val json = JsonParser.parseString(response).asJsonObject
            val places =
                json.getAsJsonObject("result").getAsJsonObject("place").getAsJsonArray("list").map {
                    val place = it.asJsonObject
                    Place(
                        place["x"].asDouble,
                        place["y"].asDouble,
                        place["id"].asString,
                        place["name"].asString,
                        place["address"].asString,
                    )
                }
            return places
        }
    }
