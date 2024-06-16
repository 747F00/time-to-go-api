package org.f00.timetogo.pubtrans

import org.f00.timetogo.place.Place

data class PubtransPlace(
    override val latitude: Double?,
    override val longitude: Double?,
    override val id: String,
    override val name: String,
    override val address: String,
) : Place {
    @Override
    override fun toString(): String {
        return "$latitude,$longitude,placeId=$id,name=$name"
    }
}
