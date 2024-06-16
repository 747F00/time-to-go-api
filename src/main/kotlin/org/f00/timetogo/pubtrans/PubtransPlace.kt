package org.f00.timetogo.place

data class Place(
    val latitude: Double?,
    val longitude: Double?,
    val id: String,
    val name: String,
    val address: String,
) {
    @Override
    override fun toString(): String {
        return "$latitude,$longitude,placeId=$id,name=$name"
    }
}
