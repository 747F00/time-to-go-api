package org.f00.timetogo.place

import org.springframework.stereotype.Component

@Component
class PlaceConverter() {
    fun convertToPlace(placeInput: PlaceInput): Place {
        return Place(placeInput.longitude, placeInput.latitude, placeInput.id, placeInput.name, placeInput.address)
    }

    fun convertToPlaceInput(place: Place): PlaceInput {
        return PlaceInput(place.longitude, place.latitude, place.id, place.name, place.address)
    }
}
