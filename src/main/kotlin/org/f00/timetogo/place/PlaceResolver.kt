package org.f00.timetogo.place

import org.f00.timetogo.bike.BikeService
import org.f00.timetogo.pubtrans.PubtransService
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.stereotype.Controller
import java.time.LocalDateTime

@Controller
class PlaceResolver(
    private val placeService: PlaceService,
    private val placeConverter: PlaceConverter,
    private val pubtransService: PubtransService,
    private val bikeService: BikeService,
) {
    @QueryMapping
    fun places(
        @Argument long: String?,
        @Argument lat: String?,
        @Argument placeName: String,
    ): List<Place> {
        return pubtransService.getPlaces(placeName, long, lat)
    }

    @QueryMapping
    fun departureTime(
        @Argument departure: PlaceInput,
        @Argument arrival: PlaceInput,
        @Argument arrivalTime: LocalDateTime,
        @Argument trans: String,
    ): LocalDateTime {
        return when (trans) {
            "pubtrans" -> {
                val startPlace = placeConverter.convertToPubtransPlace(departure)
                val endPlace = placeConverter.convertToPubtransPlace(arrival)
                placeService.getDepartureTime(startPlace, endPlace, arrivalTime, trans)
            }

            "bike" -> {
                val startPlace = placeConverter.convertToBikePlace(departure)
                val endPlace = placeConverter.convertToBikePlace(arrival)
                placeService.getDepartureTime(startPlace, endPlace, arrivalTime, trans)
            }

            else -> throw IllegalArgumentException("Unknown transport type: $trans")
        }
    }
}
