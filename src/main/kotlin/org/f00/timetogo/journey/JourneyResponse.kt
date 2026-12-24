package org.f00.timetogo.journey

import org.f00.timetogo.place.Place
import java.time.LocalDateTime

// The API contract for a Journey. Deliberately excludes deviceToken (an APNs
// credential), lastPolledAt and departureAlertSent (internal scheduler bookkeeping) —
// see Journey for the full internal state.
data class JourneyResponse(
    val id: String,
    val deviceId: String,
    val arrivalDeadline: LocalDateTime,
    val departureLocation: Place,
    val destination: Place,
    val destinationBufferMinutes: Int,
    val firstFloorEgressMinutes: Int,
    val candidateRoutes: List<CandidateRoute>,
    val notificationLeadTimeMinutes: Int,
    val arrivalNotificationThresholdMinutes: Int,
    val monitoringState: MonitoringState,
    val selectedRouteId: String?,
    val leaveBy: LocalDateTime?,
    val lastLiveDelaySeconds: Int,
    val createdAt: LocalDateTime,
) {
    companion object {
        fun from(journey: Journey) =
            JourneyResponse(
                id = journey.id,
                deviceId = journey.deviceId,
                arrivalDeadline = journey.arrivalDeadline,
                departureLocation = journey.departureLocation,
                destination = journey.destination,
                destinationBufferMinutes = journey.destinationBufferMinutes,
                firstFloorEgressMinutes = journey.firstFloorEgressMinutes,
                candidateRoutes = journey.candidateRoutes,
                notificationLeadTimeMinutes = journey.notificationLeadTimeMinutes,
                arrivalNotificationThresholdMinutes = journey.arrivalNotificationThresholdMinutes,
                monitoringState = journey.monitoringState,
                selectedRouteId = journey.selectedRouteId,
                leaveBy = journey.leaveBy,
                lastLiveDelaySeconds = journey.lastLiveDelaySeconds,
                createdAt = journey.createdAt,
            )
    }
}
