package org.f00.timetogo.journey

import org.f00.timetogo.exception.ConflictException
import org.f00.timetogo.exception.CustomException
import org.f00.timetogo.navigator.NavigatorService
import org.f00.timetogo.navigator.Transportation
import org.f00.timetogo.place.PlaceConverter
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID

@RestController
@RequestMapping("/journeys")
class JourneyController(
    private val placeConverter: PlaceConverter,
    private val navigatorService: NavigatorService,
    private val monitorService: JourneyMonitorService,
    private val repository: JourneyRepository,
    private val clock: Clock,
) {
    @PostMapping
    fun createJourney(
        @RequestBody request: CreateJourneyRequest,
    ): ResponseEntity<JourneyResponse> {
        // Before the ODsay call below: a rejected request must not spend quota.
        validate(request)

        if (repository.findActiveByDeviceId(request.deviceId) != null) {
            throw ConflictException("이미 진행 중인 여정이 있어요. 기존 여정을 취소한 뒤 다시 시도해 주세요.")
        }

        val departure = placeConverter.toPlace(request.departure)
        val destination = placeConverter.toPlace(request.destination)

        val path =
            navigatorService.getDeparturePath(
                departure,
                destination,
                request.arrivalDeadline,
                Transportation.PUBTRANS,
            )
        // ponytail: ODsay returns a single route today, so there is exactly one candidate.
        val candidate = CandidateRoute(UUID.randomUUID().toString(), path.routes, path.duration)

        val journey =
            Journey(
                id = UUID.randomUUID().toString(),
                deviceId = request.deviceId,
                deviceToken = request.deviceToken,
                arrivalDeadline = request.arrivalDeadline,
                destination = destination,
                departureLocation = departure,
                destinationBufferMinutes = request.destinationBufferMinutes,
                firstFloorEgressMinutes = request.firstFloorEgressMinutes,
                candidateRoutes = listOf(candidate),
                notificationLeadTimeMinutes = request.notificationLeadTimeMinutes,
                arrivalNotificationThresholdMinutes = request.arrivalNotificationThresholdMinutes,
                // Explicit rather than the data-class default, which is host-zone.
                createdAt = LocalDateTime.now(clock),
            )

        // Tick once now so the response already carries leaveBy, instead of the
        // client waiting up to 30s for the scheduler's first pass.
        val ticked = monitorService.tick(journey, LocalDateTime.now(clock))

        // The pre-check above is a quota fast-path only; two concurrent creates for the
        // same device can both pass it. This is the actual atomic guarantee.
        val stored =
            repository.createForDevice(ticked)
                ?: throw ConflictException("이미 진행 중인 여정이 있어요. 기존 여정을 취소한 뒤 다시 시도해 주세요.")

        return ResponseEntity.status(HttpStatus.CREATED).body(JourneyResponse.from(stored))
    }

    // Explicit checks instead of @Valid: spring-boot-starter-validation is deliberately
    // not a dependency here. Order matches the brief: deadline, then device, then minutes.
    private fun validate(request: CreateJourneyRequest) {
        if (!request.arrivalDeadline.isAfter(LocalDateTime.now(clock))) {
            throw CustomException("도착 시간이 이미 지났어요. 미래 시간으로 다시 설정해 주세요.")
        }
        if (request.deviceId.isBlank() || request.deviceToken.isBlank()) {
            throw CustomException("기기 정보가 올바르지 않아요.")
        }
        if (request.destinationBufferMinutes < 0 ||
            request.firstFloorEgressMinutes < 0 ||
            request.notificationLeadTimeMinutes < 0 ||
            request.arrivalNotificationThresholdMinutes < 0
        ) {
            throw CustomException("여유 시간은 0분 이상이어야 해요.")
        }
    }

    // ponytail: idempotent — an unknown id also returns 204. A 404 would need another
    // exception type and changes no realistic client behavior; add it if one needs it.
    @DeleteMapping("/{id}")
    fun cancelJourney(
        @PathVariable id: String,
    ): ResponseEntity<Void> {
        repository.findById(id)?.let { repository.save(it.copy(monitoringState = MonitoringState.CANCELLED)) }
        return ResponseEntity.noContent().build()
    }
}
