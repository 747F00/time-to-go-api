package org.f00.timetogo.journey

import org.f00.timetogo.navigator.Route
import org.f00.timetogo.place.Place
import java.time.LocalDateTime

data class Journey(
    val id: String,
    val deviceId: String,
    val deviceToken: String,
    val arrivalDeadline: LocalDateTime,
    val destination: Place,
    val departureLocation: Place,
    val destinationBufferMinutes: Int,
    val firstFloorEgressMinutes: Int,
    val candidateRoutes: List<CandidateRoute>,
    val notificationLeadTimeMinutes: Int,
    val arrivalNotificationThresholdMinutes: Int,
    val monitoringState: MonitoringState = MonitoringState.ACTIVE,
    val selectedRouteId: String? = null,
    val leaveBy: LocalDateTime? = null,
    val lastPolledAt: LocalDateTime? = null,
    val lastLiveDelaySeconds: Int = 0,
    val departureAlertSent: Boolean = false,
    val createdAt: LocalDateTime = LocalDateTime.now(),
)

data class CandidateRoute(
    val id: String,
    val routes: List<Route>,
    val baseDurationSeconds: Int,
)

enum class MonitoringState {
    PENDING,
    ACTIVE,
    COMPLETED,
    CANCELLED,
}

data class JourneySnapshot(
    val journeyId: String,
    val selectedRouteId: String,
    val leaveBy: LocalDateTime,
    val totalTravelTimeSeconds: Int,
    val liveDelaySeconds: Int,
)
