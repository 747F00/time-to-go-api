package org.f00.timetogo.config

import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfig(
    private val corsProperties: CorsProperties,
) : WebMvcConfigurer {
    override fun addCorsMappings(registry: CorsRegistry) {
        val mapping =
            registry.addMapping("/**")
                .allowedMethods("GET", "POST", "DELETE", "OPTIONS")
                .allowedHeaders("*")

        val origins = corsProperties.allowedOrigins
        if (origins.isEmpty() || origins.contains("*")) {
            // allowedOriginPatterns is required (instead of allowedOrigins) when using "*".
            mapping.allowedOriginPatterns("*")
        } else {
            mapping.allowedOrigins(*origins.toTypedArray())
        }
    }
}
