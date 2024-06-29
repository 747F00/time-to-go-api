package org.f00.timetogo.pubtrans

import com.google.gson.JsonParser
import org.f00.timetogo.config.ArrivalTimeProperties
import org.f00.timetogo.config.PlaceUrlProperties
import org.f00.timetogo.place.Place
import org.f00.timetogo.place.USER_AGENT
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Service
class PubtransService
    @Autowired
    constructor(
        private val arrivalTime: ArrivalTimeProperties,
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

        fun getPubtransArrivalTime(
            startPlace: Place,
            endPlace: Place,
            departureTime: LocalDateTime,
        ): LocalDateTime {
            val urlString = arrivalTime.pubtrans
            val completeUrl =
                urlString.replace("{encodedStartPlace}", startPlace.toUtfString()).replace("{encodedEndPlace}", endPlace.toUtfString())
                    .replace("departureTimeFormatted", departureTime.toString())
            val response =
                URL(completeUrl.toString()).openConnection().apply {
                    setRequestProperty("User-Agent", USER_AGENT)
                }.getInputStream().bufferedReader().readText()
            val arrivalTime = response.split("\"arrivalTime\":")[1].split(",")[0].replace("\"", "")
            return LocalDateTime.parse(arrivalTime, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        }
    }
