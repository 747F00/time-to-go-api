package org.f00.timetogo.journey

import com.fasterxml.jackson.databind.ObjectMapper
import org.f00.timetogo.exception.CustomException
import org.f00.timetogo.navigator.OdsayService
import org.f00.timetogo.navigator.Route
import org.f00.timetogo.navigator.Vehicle
import org.f00.timetogo.place.Place
import org.f00.timetogo.place.PlaceInput
import org.f00.timetogo.place.PlaceService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Drives the real [JourneyController], JSON (de)serialization, the global exception
 * handler and the in-memory [JourneyRepository] through MockMvc. Only the
 * network-calling beans ([PlaceService], [OdsayService], [LiveTransitService]) are
 * mocked, so no live Kakao/ODsay/Seoul call is made.
 */
@SpringBootTest
@AutoConfigureMockMvc
class JourneyWebLayerTest {
    // ponytail: a plain constant Instant, shared by the bean below and by
    // arrivalDeadline's initializer, sidesteps @Autowired field-injection ordering —
    // Kotlin property initializers run during construction, before Spring populates
    // @Autowired fields, so arrivalDeadline can't read an injected Clock directly.
    companion object {
        private val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        private val FIXED_NOW: LocalDateTime = LocalDateTime.of(2026, 9, 21, 9, 0, 0)
    }

    @TestConfiguration
    class FixedClockConfig {
        // Named differently from the production `clock` bean (ClockConfig.clock) —
        // Spring Boot disallows same-name bean overriding by default, so this needs
        // its own name and relies on @Primary to win autowiring by type.
        @Bean
        @Primary
        fun fixedClock(): Clock = Clock.fixed(FIXED_NOW.atZone(ZONE).toInstant(), ZONE)
    }

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @Autowired
    lateinit var repository: JourneyRepository

    @MockBean
    lateinit var placeService: PlaceService

    @MockBean
    lateinit var odsayService: OdsayService

    // Unstubbed: Mockito returns 0 for the Int delay, i.e. "no live delay".
    @MockBean
    lateinit var liveTransitService: LiveTransitService

    private val departureInput = PlaceInput(127.0, 37.0, "s", "출발지", "서울 출발구")
    private val destinationInput = PlaceInput(127.1, 37.1, "e", "도착지", "서울 도착구")
    private val departurePlace = Place(127.0, 37.0, "s", "출발지", "서울 출발구")
    private val destinationPlace = Place(127.1, 37.1, "e", "도착지", "서울 도착구")
    private val routes = listOf(Route("SUBWAY", 1800, listOf(Vehicle("2호선", "#00A84D", "#00A84D", "출발지", "도착지"))))

    /** Derived from the fixed clock (FIXED_NOW), comfortably in its future. */
    private val arrivalDeadline: LocalDateTime = FIXED_NOW.plusHours(2)

    private fun request(deviceId: String) =
        CreateJourneyRequest(
            departure = departureInput,
            destination = destinationInput,
            arrivalDeadline = arrivalDeadline,
            deviceId = deviceId,
            deviceToken = "token-$deviceId",
            destinationBufferMinutes = 5,
            firstFloorEgressMinutes = 2,
            notificationLeadTimeMinutes = 10,
            arrivalNotificationThresholdMinutes = 3,
        )

    private fun createRequest(deviceId: String) =
        post("/journeys")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request(deviceId)))

    private fun createRequest(body: CreateJourneyRequest) =
        post("/journeys")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body))

    private fun givenRouteFound() {
        given(odsayService.search(departurePlace, destinationPlace))
            .willReturn(OdsayService.TransitResult(1800, routes))
    }

    @Test
    fun `POST journeys creates an active journey with leave-by already computed`() {
        givenRouteFound()

        val body =
            mockMvc.perform(createRequest("d-create"))
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.id").isNotEmpty)
                .andExpect(jsonPath("$.deviceId").value("d-create"))
                .andExpect(jsonPath("$.monitoringState").value("ACTIVE"))
                .andExpect(jsonPath("$.candidateRoutes[0].baseDurationSeconds").value(1800))
                .andExpect(jsonPath("$.candidateRoutes[0].routes[0].vehicles[0].name").value("2호선"))
                .andExpect(jsonPath("$.selectedRouteId").isNotEmpty)
                .andExpect(jsonPath("$.leaveBy").isNotEmpty)
                .andExpect(jsonPath("$.deviceToken").doesNotExist())
                .andReturn()
                .response.contentAsString

        // Assert the computed value as a typed LocalDateTime, not a JSON string: the
        // controller ticked once at creation, so leaveBy is already anchored.
        // arrivalDeadline (FIXED_NOW + 2h = 11:00) minus 1800s route + 5min buffer +
        // 2min egress (2220s = 37min) = 10:23:00.
        val id = objectMapper.readTree(body).get("id").asText()
        assertEquals(LocalDateTime.of(2026, 9, 21, 10, 23, 0), repository.findById(id)?.leaveBy)
    }

    @Test
    fun `POST journeys rejects a second journey for the same device with 409`() {
        givenRouteFound()

        mockMvc.perform(createRequest("d-conflict")).andExpect(status().isCreated)

        mockMvc.perform(createRequest("d-conflict"))
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.message").value("이미 진행 중인 여정이 있어요. 기존 여정을 취소한 뒤 다시 시도해 주세요."))
    }

    @Test
    fun `POST journeys does not spend an ODsay call when the device already has a journey`() {
        givenRouteFound()

        mockMvc.perform(createRequest("d-quota")).andExpect(status().isCreated)
        mockMvc.perform(createRequest("d-quota")).andExpect(status().isConflict)

        // The rejected request must not have reached ODsay (quota ~1,000/day).
        verify(odsayService, times(1)).search(departurePlace, destinationPlace)
    }

    @Test
    fun `POST journeys surfaces an unroutable trip as 400`() {
        given(odsayService.search(departurePlace, destinationPlace))
            .willThrow(CustomException("대중교통 경로를 찾을 수 없어요."))

        mockMvc.perform(createRequest("d-unroutable"))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("대중교통 경로를 찾을 수 없어요."))
    }

    @Test
    fun `DELETE journeys cancels the journey and frees the device`() {
        givenRouteFound()

        val created =
            mockMvc.perform(createRequest("d-cancel"))
                .andExpect(status().isCreated)
                .andReturn()
                .response.contentAsString
        val id = objectMapper.readTree(created).get("id").asText()

        mockMvc.perform(delete("/journeys/$id"))
            .andExpect(status().isNoContent)

        // Cancelled, not deleted — the record survives for later inspection.
        assertEquals(MonitoringState.CANCELLED, repository.findById(id)?.monitoringState)

        // The device is free to start a new journey.
        mockMvc.perform(createRequest("d-cancel"))
            .andExpect(status().isCreated)
    }

    @Test
    fun `DELETE journeys is idempotent for an unknown id`() {
        mockMvc.perform(delete("/journeys/does-not-exist"))
            .andExpect(status().isNoContent)
    }

    @Test
    fun `POST journeys rejects a past arrivalDeadline with 400`() {
        val body = request("d-past-deadline").copy(arrivalDeadline = FIXED_NOW.minusMinutes(1))

        mockMvc.perform(createRequest(body))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("도착 시간이 이미 지났어요. 미래 시간으로 다시 설정해 주세요."))
    }

    @Test
    fun `POST journeys rejects a blank deviceId with 400`() {
        val body = request("").copy(deviceToken = "token-blank-device-id")

        mockMvc.perform(createRequest(body))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("기기 정보가 올바르지 않아요."))
    }

    @Test
    fun `POST journeys rejects a negative destinationBufferMinutes with 400`() {
        val body = request("d-negative-buffer").copy(destinationBufferMinutes = -1000)

        mockMvc.perform(createRequest(body))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("여유 시간은 0분 이상이어야 해요."))
    }

    @Test
    fun `POST journeys does not spend an ODsay call when the request fails validation`() {
        val body = request("d-quota-validation").copy(arrivalDeadline = FIXED_NOW.minusMinutes(1))

        mockMvc.perform(createRequest(body)).andExpect(status().isBadRequest)

        // Validation must reject before the routing call (ODsay quota ~1,000/day).
        verify(odsayService, never()).search(departurePlace, destinationPlace)
    }
}
