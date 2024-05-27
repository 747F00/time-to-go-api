package org.f00.timetogo.place

import com.google.gson.JsonParser
import org.f00.timetogo.config.ArrivalTimeProperties
import org.f00.timetogo.config.PlaceUrlProperties
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Service
class PlaceService
    @Autowired
    constructor(
        private val placeUrl: PlaceUrlProperties,
        private val arrivalTime: ArrivalTimeProperties,
    ) {
        private val userAgentString: String =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36"

        fun getPlace(
            placeName: String,
            long: String?,
            lat: String?,
        ): Place {
            val placeName = URLEncoder.encode(placeName, "UTF-8")
            val searchCoord = if (!long.isNullOrBlank() && !lat.isNullOrBlank() && long != "null" && lat != "null") "$long%3B$lat" else ""
            var urlString = placeUrl.placeName.replace("{placeName}", placeName)

            val completeUrl = if (!searchCoord.isNullOrBlank()) "$urlString$searchCoord&boundary=" else urlString + "&boundary="

            println("Generated URL: $completeUrl")

            val response =
                URL(completeUrl.toString()).openConnection().apply {
                    setRequestProperty("User-Agent", userAgentString)
                }.getInputStream().bufferedReader().readText()
            val json = JsonParser.parseString(response).asJsonObject
            println(json.toString())
            val place = json.getAsJsonObject("result").getAsJsonObject("place").getAsJsonArray("list")[0].asJsonObject
            return Place(
                place["x"].asDouble,
                place["y"].asDouble,
                place["id"].asString,
                place["name"].asString,
                place["address"].asString,
            )
        }

        fun getArrivalTime(
            startPlace: Place,
            endPlace: Place,
            departureTime: LocalDateTime,
            trans: String,
        ): LocalDateTime {
            val startPlace = getPlace(startPlace.name, startPlace.latitude.toString(), startPlace.longitude.toString())
            val endPlace = getPlace(endPlace.name, endPlace.latitude.toString(), endPlace.longitude.toString())
            val departureTimeFormatted = departureTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

            val encodedStartPlace = URLEncoder.encode(startPlace.toString(), "UTF-8")
            val encodedEndPlace = URLEncoder.encode(endPlace.toString(), "UTF-8")

            val urlString =
                when (trans) {
                    "pubtrans" -> arrivalTime.pubtrans
                    else -> arrivalTime.pubtrans
                }
            val completeUrl =
                urlString.replace("{encodedStartPlace}", encodedStartPlace).replace("{encodedEndPlace}", encodedEndPlace)
                    .replace("departureTimeFormatted", departureTimeFormatted)

            println("Generated URL: $completeUrl")
            val response =
                URL(completeUrl.toString()).openConnection().apply {
                    setRequestProperty("User-Agent", userAgentString)
                }.getInputStream().bufferedReader().readText()
            val arrivalTime = response.split("\"arrivalTime\":")[1].split(",")[0].replace("\"", "")
            return LocalDateTime.parse(arrivalTime, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        }

        fun getDepartureTime(
            startPlace: Place,
            endPlace: Place,
            targetArrivalTime: LocalDateTime,
            trans: String,
        ): LocalDateTime {
            val threshold = 600
            var cnt = 0
            var departureTime = LocalDateTime.now()
            println(departureTime)
            while (true) {
                val estimatedArrivalTime = getArrivalTime(startPlace, endPlace, departureTime, trans)
                val delta = ChronoUnit.SECONDS.between(estimatedArrivalTime, targetArrivalTime)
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
            return departureTime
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

            println("Generated URL: $completeUrl")

            val response =
                URL(completeUrl.toString()).openConnection().apply {
                    setRequestProperty("User-Agent", userAgentString)
                }.getInputStream().bufferedReader().readText()

            println(response.toString())
            val json = JsonParser.parseString(response).asJsonObject
            val places = json.getAsJsonObject("result").getAsJsonObject("place").getAsJsonArray("list")
            println(places.toString())
            return places.map {
                val place = it.asJsonObject
                Place(
                    place["x"].asDouble,
                    place["y"].asDouble,
                    place["id"].asString,
                    place["name"].asString,
                    place["address"].asString,
                )
            }
        }
    }
