package org.f00.timetogo.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration
@ConfigurationProperties(prefix = "app.seoul")
class SeoulProperties {
    lateinit var apikey: String
}
