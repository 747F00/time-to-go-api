package org.f00.timetogo.journey

import org.f00.timetogo.config.SeoulProperties
import org.f00.timetogo.config.TagoProperties
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LiveTransitServiceTest {
    private val service = LiveTransitService(SeoulProperties().apply { apikey = "k" }, TagoProperties().apply { apikey = "k" })

    private val seoulBody =
        """
        {"realtimeArrivalList":[
          {"subwayId":"1002","updnLine":"상행","trainLineNm":"성수행","barvlDt":"240"},
          {"subwayId":"1002","updnLine":"하행","trainLineNm":"신도림행","barvlDt":"90"},
          {"subwayId":"1077","updnLine":"상행","trainLineNm":"신사행","barvlDt":"30"}
        ]}
        """.trimIndent()

    @Test
    fun `picks the soonest arrival on the matching line`() {
        assertEquals(90, service.parseSeoulArrivalSeconds(seoulBody, "2호선"))
    }

    @Test
    fun `unknown line name falls back to soonest arrival at the station`() {
        assertEquals(30, service.parseSeoulArrivalSeconds(seoulBody, "김포골드라인"))
    }

    @Test
    fun `error body yields null`() {
        assertNull(service.parseSeoulArrivalSeconds("""{"status":500,"message":"인증키 오류"}""", "2호선"))
    }
}
