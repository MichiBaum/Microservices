package com.michibaum.fitness_service.fitbit.oauth

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "fitbit.oauth")
data class FitbitOAuthProperties(
    var clientId: String = "",
    var clientSecret: String = "",
)