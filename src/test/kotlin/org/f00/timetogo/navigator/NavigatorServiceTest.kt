package org.f00.timetogo.navigator

import org.f00.timetogo.exception.CustomException
import org.f00.timetogo.place.Place
import org.f00.timetogo.place.PlaceService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import java.time.LocalDateTime

class NavigatorServiceTest {
    private val odsayService = mock(OdsayService::class.java)
    private val placeService = mock(PlaceService::class.java)
    private val navigatorService = NavigatorService(odsayService, placeService)

    private fun place(
        name: String,
        longitude: Double?,
        latitude: Double?,
    ) = Place(longitude, latitude, "id-$name", name, "addr-$name")

    @Test
    fun `rejects every non public-transit mode without touching ODsay`() {
        val start = place("start", 127.0, 37.0)
        val end = place("end", 127.1, 37.1)

        for (mode in listOf(Transportation.BIKE, Transportation.CAR, Transportation.WALK)) {
            val ex =
                assertThrows<CustomException> {
                    navigatorService.getDeparturePath(start, end, LocalDateTime.now(), mode)
                }
            assertEquals("현재는 대중교통 길찾기만 지원해요.", ex.message)
        }
        verifyNoInteractions(odsayService)
    }

    @Test
    fun `throws when ODsay returns no routes`() {
        val start = place("start", 127.0, 37.0)
        val end = place("end", 127.1, 37.1)
        given(odsayService.search(start, end)).willReturn(OdsayService.TransitResult(0, emptyList()))

        val ex =
            assertThrows<CustomException> {
                navigatorService.getDeparturePath(start, end, LocalDateTime.now(), Transportation.PUBTRANS)
            }
        assertEquals("대중교통 경로를 찾을 수 없어요.", ex.message)
    }

    @Test
    fun `computes departure time as arrival minus the total trip time`() {
        val start = place("start", 127.0, 37.0)
        val end = place("end", 127.1, 37.1)
        val routes = listOf(Route("SUBWAY", 900, emptyList()))
        given(odsayService.search(start, end)).willReturn(OdsayService.TransitResult(900, routes))

        val arrival = LocalDateTime.of(2026, 6, 23, 9, 0, 0)
        val path = navigatorService.getDeparturePath(start, end, arrival, Transportation.PUBTRANS)

        assertEquals(LocalDateTime.of(2026, 6, 23, 8, 45, 0), path.departureTime)
        assertEquals(900, path.duration)
        assertEquals(routes, path.routes)
    }

    @Test
    fun `reuses coordinates already on the places and never calls Kakao`() {
        val start = place("start", 127.0, 37.0)
        val end = place("end", 127.1, 37.1)
        given(odsayService.search(start, end))
            .willReturn(OdsayService.TransitResult(60, listOf(Route("WALKING", 60, emptyList()))))

        navigatorService.getDeparturePath(start, end, LocalDateTime.now(), Transportation.PUBTRANS)

        verifyNoInteractions(placeService)
    }

    @Test
    fun `resolves missing coordinates through Kakao before routing`() {
        val start = place("origin", null, null)
        val resolvedStart = place("origin", 127.0, 37.0)
        val end = place("dest", 127.1, 37.1)
        given(placeService.getPlace("origin", null, null)).willReturn(resolvedStart)
        given(odsayService.search(resolvedStart, end))
            .willReturn(OdsayService.TransitResult(120, listOf(Route("BUS", 120, emptyList()))))

        val arrival = LocalDateTime.of(2026, 6, 23, 10, 0, 0)
        val path = navigatorService.getDeparturePath(start, end, arrival, Transportation.PUBTRANS)

        verify(placeService).getPlace("origin", null, null)
        verify(odsayService).search(resolvedStart, end)
        assertEquals(LocalDateTime.of(2026, 6, 23, 9, 58, 0), path.departureTime)
    }
}
