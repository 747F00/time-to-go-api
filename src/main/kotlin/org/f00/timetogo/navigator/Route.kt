package org.f00.timetogo.navigator

import kotlinx.serialization.Serializable

@Serializable
data class Route(
    val type: String,
    val duration: Int,
    val vehicles: List<Vehicle>,
)
