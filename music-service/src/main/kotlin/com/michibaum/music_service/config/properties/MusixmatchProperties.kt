package com.michibaum.music_service.config.properties

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "musixmatch")
data class MusixmatchProperties(
    var apiKey: String = ""
)