package org.f00.timetogo.config

import org.f00.timetogo.navigator.OdsayService
import org.f00.timetogo.place.PlaceService
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest
@AutoConfigureMockMvc
class CorsConfigTest {
    @Autowired
    lateinit var mockMvc: MockMvc

    @MockBean
    lateinit var placeService: PlaceService

    @MockBean
    lateinit var odsayService: OdsayService

    @Test
    fun `production origin is allowed for a simple GET`() {
        mockMvc.perform(
            get("/places")
                .param("placeName", "test")
                .header("Origin", PRODUCTION_ORIGIN),
        )
            .andExpect(status().isOk)
            .andExpect(header().string("Access-Control-Allow-Origin", PRODUCTION_ORIGIN))
    }

    @Test
    fun `production origin is allowed for a preflight request`() {
        mockMvc.perform(
            options("/departure-time")
                .header("Origin", PRODUCTION_ORIGIN)
                .header("Access-Control-Request-Method", "GET"),
        )
            .andExpect(status().isOk)
            .andExpect(header().string("Access-Control-Allow-Origin", PRODUCTION_ORIGIN))
    }

    @Test
    fun `local origin is allowed when configured`() {
        mockMvc.perform(
            get("/places")
                .param("placeName", "test")
                .header("Origin", LOCAL_ORIGIN),
        )
            .andExpect(status().isOk)
            .andExpect(header().string("Access-Control-Allow-Origin", LOCAL_ORIGIN))
    }

    @Test
    fun `disallowed origin is rejected`() {
        mockMvc.perform(
            get("/places")
                .param("placeName", "test")
                .header("Origin", OTHER_ORIGIN),
        )
            .andExpect(status().isForbidden)
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
    }

    @Test
    fun `production origin may preflight a journey create`() {
        mockMvc.perform(
            options("/journeys")
                .header("Origin", PRODUCTION_ORIGIN)
                .header("Access-Control-Request-Method", "POST"),
        )
            .andExpect(status().isOk)
            .andExpect(header().string("Access-Control-Allow-Origin", PRODUCTION_ORIGIN))
    }

    @Test
    fun `production origin may preflight a journey cancel`() {
        mockMvc.perform(
            options("/journeys/some-id")
                .header("Origin", PRODUCTION_ORIGIN)
                .header("Access-Control-Request-Method", "DELETE"),
        )
            .andExpect(status().isOk)
            .andExpect(header().string("Access-Control-Allow-Origin", PRODUCTION_ORIGIN))
    }

    companion object {
        private const val PRODUCTION_ORIGIN = "https://time-to-go.seheon.kr"
        private const val LOCAL_ORIGIN = "http://localhost:3000"
        private const val OTHER_ORIGIN = "https://example.com"
    }
}
