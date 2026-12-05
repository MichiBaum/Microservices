package com.michibaum.music_service.config.properties

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "apis")
data class ApisProperties(
    var userAgent: String = ""
)
