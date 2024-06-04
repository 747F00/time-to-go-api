package org.f00.timetogo.place

import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.stereotype.Controller
import java.time.LocalDateTime

@Controller
class PlaceResolver(private val placeService: PlaceService, private val placeConverter: PlaceConverter) {
    @QueryMapping
    fun places(
        @Argument long: String?,
        @Argument lat: String?,
        @Argument placeName: String,
    ): List<Place> {
        return placeService.getPlaces(placeName, long, lat)
    }

    @QueryMapping
    fun departureTime(
        @Argument departure: PlaceInput,
        @Argument arrival: PlaceInput,
        @Argument arrivalTime: LocalDateTime,
        @Argument trans: String,
    ): LocalDateTime {
        val startPlace = placeConverter.convertToPlace(departure)
        val endPlace = placeConverter.convertToPlace(arrival)
        return placeService.getDepartureTime(startPlace, endPlace, arrivalTime, trans)
    }
}
