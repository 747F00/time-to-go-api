package org.f00.timetogo.navigator

import org.f00.timetogo.place.PlaceConverter
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/departure-time")
class NavigatorController(
    private val navigatorService: NavigatorService,
    private val placeConverter: PlaceConverter,
) {
    @PostMapping
    fun getDepartureTime(
        @RequestBody request: DepartureTimeRequest,
    ): Path {
        val departure = placeConverter.toPlace(request.departure)
        val arrival = placeConverter.toPlace(request.arrival)
        val departureTime =
            navigatorService.getDepartureTime(
                departure,
                arrival,
                request.arrivalTime,
                request.transportation,
            )
        return navigatorService.getPath(departure, arrival, departureTime)
    }
}
