package org.f00.timetogo.place
import org.springframework.stereotype.Component

@Component
class PlaceConverter() {
    fun toPlace(placeInput: PlaceInput): Place {
        return Place(placeInput.longitude, placeInput.latitude, placeInput.id, placeInput.name, placeInput.address)
    }
}
