package org.f00.timetogo.navigator

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TransitColorsTest {
    @Test
    fun `maps known subway codes to their line color`() {
        assertEquals("#0052A4", TransitColors.forSubway(1))
        assertEquals("#00A84D", TransitColors.forSubway(2))
        assertEquals("#747F00", TransitColors.forSubway(7))
        assertEquals("#BDB092", TransitColors.forSubway(9))
    }

    @Test
    fun `falls back to gray for unknown or missing subway codes`() {
        assertEquals("#A0A0A0", TransitColors.forSubway(99))
        assertEquals("#A0A0A0", TransitColors.forSubway(null))
    }

    @Test
    fun `maps known bus types to their color`() {
        assertEquals("#33CC99", TransitColors.forBus(1))
        assertEquals("#0068B7", TransitColors.forBus(11))
        assertEquals("#53B332", TransitColors.forBus(12))
        assertEquals("#E60012", TransitColors.forBus(14))
    }

    @Test
    fun `falls back to blue for unknown or missing bus types`() {
        // Bus uses a different fallback color than subway.
        assertEquals("#3D5BAB", TransitColors.forBus(99))
        assertEquals("#3D5BAB", TransitColors.forBus(null))
    }
}
