package org.f00.timetogo.journey

import org.f00.timetogo.place.PlaceInput
import java.time.LocalDateTime

data class CreateJourneyRequest(
    val departure: PlaceInput,
    val destination: PlaceInput,
    val arrivalDeadline: LocalDateTime,
    val deviceId: String,
    val deviceToken: String,
    val destinationBufferMinutes: Int,
    val firstFloorEgressMinutes: Int,
    val notificationLeadTimeMinutes: Int,
    val arrivalNotificationThresholdMinutes: Int,
)
