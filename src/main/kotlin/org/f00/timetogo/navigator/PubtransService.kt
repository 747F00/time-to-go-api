package org.f00.timetogo.pubtrans

import org.f00.timetogo.config.ArrivalTimeProperties
import org.f00.timetogo.place.MapService
import org.f00.timetogo.place.Place
import org.f00.timetogo.place.USER_AGENT
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Service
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
            val response =
                URL(completeUrl.toString()).openConnection().apply {
                    setRequestProperty("User-Agent", USER_AGENT)
                }.getInputStream().bufferedReader().readText()
            val arrivalTime = response.split("\"arrivalTime\":")[1].split(",")[0].replace("\"", "")
            return LocalDateTime.parse(arrivalTime, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        }
    }
