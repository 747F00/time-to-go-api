package org.f00.timetogo.place

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/places")
class PlaceController(
    private val placeService: PlaceService,
) {
    @GetMapping
    fun getPlaces(
        @RequestParam placeName: String,
        @RequestParam(required = false) long: String?,
        @RequestParam(required = false) lat: String?,
    ): List<Place> {
        return placeService.getPlaces(placeName, long, lat)
    }
}
