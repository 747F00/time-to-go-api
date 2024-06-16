package org.f00.timetogo.place

interface Place {
    val latitude: Double?
    val longitude: Double?
    val id: String
    val name: String
    val address: String

    override fun toString(): String
}
