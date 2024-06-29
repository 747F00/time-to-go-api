package org.f00.timetogo.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration
@ConfigurationProperties(prefix = "app.naver.url.arrival-time")
class ArrivalTimeProperties {
    lateinit var pubtrans: String
    lateinit var bike: String
}
