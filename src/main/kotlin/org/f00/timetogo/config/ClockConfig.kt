package org.f00.timetogo.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.ZoneId

@Configuration
class ClockConfig {
    /**
     * Pinned to Seoul rather than the host zone: this service routes Seoul buses and
     * subways, every LocalDateTime it handles is zone-less and written by a Korean
     * client, and the production container runs in UTC — so a host-derived clock would
     * judge deadlines and fire departure alerts 9 hours out.
     */
    @Bean
    fun clock(): Clock = Clock.system(SEOUL)

    companion object {
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
