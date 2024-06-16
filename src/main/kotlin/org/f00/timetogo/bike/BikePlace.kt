package org.f00.timetogo.bike

import org.f00.timetogo.place.Place

data class BikePlace(
    override val latitude: Double?,
    override val longitude: Double?,
    override val id: String,
    override val name: String,
    override val address: String,
) : Place {
    @Override
    override fun toString(): String {
        return "$latitude,$longitude,placeid=$id,name=$name"
    }
}
