package org.f00.timetogo.place

import java.net.URLEncoder

data class Place(
    val latitude: Double?,
    val longitude: Double?,
    val id: String,
    val name: String,
    val address: String,
) {
    @Override
    override fun toString(): String {
        return "$latitude,$longitude,placeId=$id,placeid=$id,name=$name"
    }

    fun toUtfString(): String {
        return URLEncoder.encode(toString(), "UTF-8")
    }
}
