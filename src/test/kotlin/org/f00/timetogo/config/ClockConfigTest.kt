package org.f00.timetogo.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.ZoneId
import java.util.TimeZone

class ClockConfigTest {
    /**
     * Every LocalDateTime in this service is zone-less and comes from a Korean client,
     * and the scheduler compares those values against the clock's "now". The production
     * container (eclipse-temurin alpine, no TZ set) runs in UTC, so a host-derived clock
     * would read 9 hours behind its own clients and fire departure alerts that late.
     *
     * This test forces a non-Seoul JVM default precisely because the dev host is already
     * KST — without that, the assertion would pass even if the clock followed the host.
     */
    @Test
    fun `clock is anchored to Seoul and does not follow the host timezone`() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

            assertEquals(ZoneId.of("Asia/Seoul"), ClockConfig().clock().zone)
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
