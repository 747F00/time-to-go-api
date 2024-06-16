package org.f00.timetogo.place

import org.f00.timetogo.bike.BikePlace
import org.f00.timetogo.pubtrans.PubtransPlace
import org.springframework.stereotype.Component

@Component
class PlaceConverter() {
    fun convertToPubtransPlace(placeInput: PlaceInput): PubtransPlace {
        return PubtransPlace(placeInput.longitude, placeInput.latitude, placeInput.id, placeInput.name, placeInput.address)
    }

    fun convertToBikePlace(placeInput: PlaceInput): BikePlace {
        return BikePlace(placeInput.longitude, placeInput.latitude, placeInput.id, placeInput.name, placeInput.address)
    }
}
