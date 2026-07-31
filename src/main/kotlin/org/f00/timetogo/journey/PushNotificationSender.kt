package org.f00.timetogo.journey

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Delivers journey alerts to the user's device via APNs push + Live Activity update.
 *
 * Every alert here corresponds to a "never silent" moment: an imminent departure,
 * a buffer-consuming delay, or the monitored route changing. All three are pushes,
 * not local notifications -- delivery must survive the app being backgrounded.
 */
interface PushNotificationSender {
    fun sendDepartureAlert(journey: Journey)

    fun sendBufferConsumedAlert(
        journey: Journey,
        consumedSeconds: Int,
    )

    fun sendRouteChangeAlert(
        journey: Journey,
        previousRouteId: String?,
        newRouteId: String,
    )
}

// ponytail: no Apple Developer Program membership / APNs key yet (pending purchase).
// Logs the alert instead of delivering it so the monitoring loop is fully wired and
// testable end-to-end; swap this bean for a real APNs (HTTP/2 + JWT auth) client once
// the key lands -- callers never change.
@Service
class LoggingPushNotificationSender : PushNotificationSender {
    private val log = LoggerFactory.getLogger(LoggingPushNotificationSender::class.java)

    override fun sendDepartureAlert(journey: Journey) {
        log.info("[push:stub] departure alert journey={} deviceToken={} leaveBy={}", journey.id, journey.deviceToken, journey.leaveBy)
    }

    override fun sendBufferConsumedAlert(
        journey: Journey,
        consumedSeconds: Int,
    ) {
        log.info("[push:stub] buffer-consumed alert journey={} consumedSeconds={}", journey.id, consumedSeconds)
    }

    override fun sendRouteChangeAlert(
        journey: Journey,
        previousRouteId: String?,
        newRouteId: String,
    ) {
        log.info(
            "[push:stub] route-change alert journey={} previousRouteId={} newRouteId={}",
            journey.id,
            previousRouteId,
            newRouteId,
        )
    }
}
