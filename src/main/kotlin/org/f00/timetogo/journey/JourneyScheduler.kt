package org.f00.timetogo.journey

import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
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
    private val clock: Clock,
) {
    @Scheduled(fixedRate = 30000)
    fun monitorJourneys() {
        // Seoul-anchored (see config/ClockConfig), never the host zone: this is the clock
        // that decides when departure alerts fire, and production runs in a UTC container.
        val now = LocalDateTime.now(clock)
        repository.findActive().forEach { tickOne(it, now) }
    }

    // Visible for tests: runs one journey's tick + alerting against a caller-supplied clock.
    internal fun tickOne(
        before: Journey,
        now: LocalDateTime,
    ): Journey {
        val ticked = monitor.tick(before, now)

        val selectedRouteId = ticked.selectedRouteId
        val previousRouteId = before.selectedRouteId
        val routeChanged = selectedRouteId != null && selectedRouteId != previousRouteId
        val bufferConsumed = ticked.lastLiveDelaySeconds > 0 && ticked.lastLiveDelaySeconds != before.lastLiveDelaySeconds
        val departureDue =
            !ticked.departureAlertSent && ticked.leaveBy != null &&
                ChronoUnit.MINUTES.between(now, ticked.leaveBy) <= ticked.notificationLeadTimeMinutes

        // Compute the complete final value up front, including departureAlertSent,
        // so the CAS write below is the only place state changes.
        val after = if (departureDue) ticked.copy(departureAlertSent = true) else ticked

        // If this loses, someone (e.g. a concurrent DELETE) changed the journey since
        // `before` was read: skip alerting entirely and let the next tick sort it out.
        // This trades at-least-once alerts for at-most-once — sending a departure push
        // for a journey the user just cancelled is worse than missing one tick.
        if (!repository.saveIfUnchanged(before, after)) {
            return after
        }

        if (routeChanged) {
            pushSender.sendRouteChangeAlert(after, previousRouteId, selectedRouteId!!)
        }
        if (bufferConsumed) {
            pushSender.sendBufferConsumedAlert(after, after.lastLiveDelaySeconds)
        }
        if (departureDue) {
            pushSender.sendDepartureAlert(after)
        }

        return after
    }
}
