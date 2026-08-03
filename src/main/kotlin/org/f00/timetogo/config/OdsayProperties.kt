package org.f00.timetogo.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration
@ConfigurationProperties(prefix = "app.odsay")
class OdsayProperties {
    lateinit var apikey: String
}
