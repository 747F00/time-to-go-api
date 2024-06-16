package org.f00.timetogo.pubtrans

import org.f00.timetogo.place.PlaceConverter
import org.f00.timetogo.place.PlaceInput
import org.f00.timetogo.place.PlaceService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.stereotype.Controller
import java.time.LocalDateTime

@Controller
class PubtransPlaceResolver(
    private val placeService: PlaceService,
    private val placeConverter: PlaceConverter,
    private val pubtransService: PubtransService,
    ){
    @QueryMapping
    fun places(
        @Argument long: String?,
        @Argument lat: String?,
        @Argument placeName: String,
    ): List<PubtransPlace> {
        return pubtransService.getPlaces(placeName, long, lat)
    }

    @QueryMapping
    fun departureTime(
        @Argument departure: PlaceInput,
        @Argument arrival: PlaceInput,
        @Argument arrivalTime: LocalDateTime,
        @Argument trans: String,
    ): LocalDateTime {
        val startPlace = placeConverter.convertToPubtransPlace(departure)
        val endPlace = placeConverter.convertToPubtransPlace(arrival)
        return placeService.getDepartureTime(startPlace, endPlace, arrivalTime, trans)
    }
}
