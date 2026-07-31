package org.f00.timetogo.journey

import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@Configuration
@EnableScheduling
class JourneySchedulingConfig

@Component
class JourneyScheduler(
    private val monitor: JourneyMonitorService,
    private val repository: JourneyRepository,
    private val pushSender: PushNotificationSender,
) {
    @Scheduled(fixedRate = 30000)
    fun monitorJourneys() {
        val now = LocalDateTime.now()
        repository.findActive().forEach { tickOne(it, now) }
    }

    // Visible for tests: runs one journey's tick + alerting against a caller-supplied clock.
    internal fun tickOne(
        before: Journey,
        now: LocalDateTime,
    ): Journey {
        var after = monitor.tick(before, now)

        val selectedRouteId = after.selectedRouteId
        if (selectedRouteId != null && selectedRouteId != before.selectedRouteId) {
            pushSender.sendRouteChangeAlert(after, before.selectedRouteId, selectedRouteId)
        }

        if (after.lastLiveDelaySeconds > 0 && after.lastLiveDelaySeconds != before.lastLiveDelaySeconds) {
            pushSender.sendBufferConsumedAlert(after, after.lastLiveDelaySeconds)
        }

        if (!after.departureAlertSent && after.leaveBy != null &&
            ChronoUnit.MINUTES.between(now, after.leaveBy) <= after.notificationLeadTimeMinutes
        ) {
            pushSender.sendDepartureAlert(after)
            after = after.copy(departureAlertSent = true)
        }

        repository.save(after)
        return after
    }
}
