package org.f00.timetogo.place

import org.f00.timetogo.navigator.NavigatorService
import org.f00.timetogo.navigator.Path
import org.f00.timetogo.navigator.Transportation
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.stereotype.Controller
import java.time.LocalDateTime

@Controller
class PlaceResolver(
    private val placeService: PlaceService,
    private val placeConverter: PlaceConverter,
    private val navigatorService: NavigatorService,
) {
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
        @Argument transportation: Transportation,
    ): Path {
        val departureTime =
            navigatorService.getDepartureTime(
                placeConverter.toPlace(departure),
                placeConverter.toPlace(arrival),
                arrivalTime,
                transportation,
            )
        return navigatorService.getPath(
            placeConverter.toPlace(departure),
            placeConverter.toPlace(arrival),
            departureTime,
        )
    }
}
