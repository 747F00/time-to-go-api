package org.f00.timetogo.place

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaceConverterTest {
    private val converter = PlaceConverter()

    @Test
    fun `maps every field including coordinates`() {
        val input = PlaceInput(127.0276, 37.4979, "id-1", "강남역", "서울 강남구 강남대로")
        val expected = Place(127.0276, 37.4979, "id-1", "강남역", "서울 강남구 강남대로")
        assertEquals(expected, converter.toPlace(input))
    }

    @Test
    fun `preserves null coordinates so they serialize as missing numbers`() {
        val input = PlaceInput(null, null, "id-2", "집", "서울")
        val expected = Place(null, null, "id-2", "집", "서울")
        assertEquals(expected, converter.toPlace(input))
    }
}
