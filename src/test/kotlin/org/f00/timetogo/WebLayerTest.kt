package org.f00.timetogo

import com.fasterxml.jackson.databind.ObjectMapper
import org.f00.timetogo.exception.CustomException
import org.f00.timetogo.navigator.OdsayService
import org.f00.timetogo.navigator.Route
import org.f00.timetogo.navigator.Vehicle
import org.f00.timetogo.place.Place
import org.f00.timetogo.place.PlaceService
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * Drives the real controllers, [org.f00.timetogo.place.PlaceConverter], JSON
 * (de)serialization and the global exception handler through MockMvc. Only the two
 * network-calling beans ([PlaceService], [OdsayService]) are mocked, so no live Kakao/ODsay
 * call is made.
 */
@SpringBootTest
@AutoConfigureMockMvc
class WebLayerTest {
    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @MockBean
    lateinit var placeService: PlaceService

    @MockBean
    lateinit var odsayService: OdsayService

    @Test
    fun `GET places returns the resolved places with numeric coordinates`() {
        given(placeService.getPlaces("강남역", null, null))
            .willReturn(listOf(Place(127.0276, 37.4979, "1", "강남역", "서울 강남구")))

        mockMvc.perform(get("/places").param("placeName", "강남역"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value("1"))
            .andExpect(jsonPath("$[0].name").value("강남역"))
            .andExpect(jsonPath("$[0].longitude").value(127.0276))
            .andExpect(jsonPath("$[0].latitude").value(37.4979))
    }

    @Test
    fun `GET places forwards the optional coordinate bias`() {
        given(placeService.getPlaces("카페", "127.1", "37.5"))
            .willReturn(listOf(Place(127.1, 37.5, "9", "카페", "서울")))

        mockMvc.perform(
            get("/places")
                .param("placeName", "카페")
                .param("long", "127.1")
                .param("lat", "37.5"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].name").value("카페"))
    }

    @Test
    fun `GET places surfaces a CustomException as HTTP 400`() {
        given(placeService.getPlaces("없는장소", null, null))
            .willThrow(CustomException("장소를 찾을 수 없어요. 올바른 장소를 입력했는지 확인해 주세요."))

        mockMvc.perform(get("/places").param("placeName", "없는장소"))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("장소를 찾을 수 없어요. 올바른 장소를 입력했는지 확인해 주세요."))
    }

    @Test
    fun `POST departure-time returns the computed path`() {
        val start = Place(127.0, 37.0, "s", "출발지", "서울 출발구")
        val end = Place(127.1, 37.1, "e", "도착지", "서울 도착구")
        val routes =
            listOf(
                Route("SUBWAY", 1800, listOf(Vehicle("2호선", "#00A84D", "#00A84D", "출발지", "도착지"))),
            )
        given(odsayService.search(start, end)).willReturn(OdsayService.TransitResult(1800, routes))

        mockMvc.perform(
            post("/departure-time")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(departureRequest("PUBTRANS"))),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.duration").value(1800))
            .andExpect(jsonPath("$.departureTime").value("2026-06-23T08:30:00"))
            .andExpect(jsonPath("$.routes[0].type").value("SUBWAY"))
            .andExpect(jsonPath("$.routes[0].vehicles[0].name").value("2호선"))
    }

    @Test
    fun `POST departure-time rejects unsupported transportation with HTTP 400`() {
        mockMvc.perform(
            post("/departure-time")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(departureRequest("CAR"))),
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("현재는 대중교통 길찾기만 지원해요."))
    }

    /** A well-formed request body that resolves to the mocked start/end places above. */
    private fun departureRequest(transportation: String) =
        mapOf(
            "departure" to
                mapOf(
                    "longitude" to 127.0,
                    "latitude" to 37.0,
                    "id" to "s",
                    "name" to "출발지",
                    "address" to "서울 출발구",
                ),
            "arrival" to
                mapOf(
                    "longitude" to 127.1,
                    "latitude" to 37.1,
                    "id" to "e",
                    "name" to "도착지",
                    "address" to "서울 도착구",
                ),
            "arrivalTime" to "2026-06-23T09:00:00",
            "transportation" to transportation,
        )
}
