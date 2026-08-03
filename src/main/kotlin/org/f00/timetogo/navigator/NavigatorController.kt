package org.f00.timetogo.navigator

import org.f00.timetogo.place.PlaceConverter
import org.f00.timetogo.place.PlaceInput
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDateTime

@RestController
@RequestMapping("/departure-time")
class NavigatorController(
    private val navigatorService: NavigatorService,
    private val placeConverter: PlaceConverter,
) {
    @GetMapping
    fun getDepartureTime(
        @RequestParam("departure_longitude", required = false) departureLongitude: Double?,
        @RequestParam("departure_latitude", required = false) departureLatitude: Double?,
        @RequestParam("departure_id") departureId: String,
        @RequestParam("departure_name") departureName: String,
        @RequestParam("departure_address") departureAddress: String,
        @RequestParam("arrival_longitude", required = false) arrivalLongitude: Double?,
        @RequestParam("arrival_latitude", required = false) arrivalLatitude: Double?,
        @RequestParam("arrival_id") arrivalId: String,
        @RequestParam("arrival_name") arrivalName: String,
        @RequestParam("arrival_address") arrivalAddress: String,
        @RequestParam("arrival_time") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) arrivalTime: LocalDateTime,
        @RequestParam transportation: Transportation,
    ): Path {
        val departure =
            placeConverter.toPlace(
                PlaceInput(departureLongitude, departureLatitude, departureId, departureName, departureAddress),
            )
        val arrival =
            placeConverter.toPlace(
                PlaceInput(arrivalLongitude, arrivalLatitude, arrivalId, arrivalName, arrivalAddress),
            )
        return navigatorService.getDeparturePath(
            departure,
            arrival,
            arrivalTime,
            transportation,
        )
    }
}
