package org.f00.timetogo.navigator

import kotlinx.serialization.Serializable

@Serializable
data class Vehicle(
    val name: String,
    val color: String,
    val darkColor: String,
    val departure: String,
    val arrival: String,
)
