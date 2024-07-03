package org.f00.timetogo.transportation

import org.f00.timetogo.config.ArrivalTimeProperties
import org.f00.timetogo.place.MapService
import org.f00.timetogo.place.Place
import org.f00.timetogo.place.USER_AGENT
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Service
import java.net.URL
import java.time.LocalDateTime

@Service
@Qualifier("bike")
class BikeService
    @Autowired
    constructor(
        private val arrivalTime: ArrivalTimeProperties,
    ) : MapService<Long> {
        override fun getArrivalTime(
            startPlace: Place,
            endPlace: Place,
            departureTime: LocalDateTime?,
        ): Long {
            val urlString = arrivalTime.bike
            val completeUrl =
                urlString.replace("{encodedStartPlace}", startPlace.toUtfString()).replace("{encodedEndPlace}", endPlace.toUtfString())
            val response =
                URL(completeUrl.toString()).openConnection().apply {
                    setRequestProperty("User-Agent", USER_AGENT)
                }.getInputStream().bufferedReader().readText()
            return response.split("\"duration\":")[1].split(",")[0].replace("\"", "").toLong()
        }
    }
