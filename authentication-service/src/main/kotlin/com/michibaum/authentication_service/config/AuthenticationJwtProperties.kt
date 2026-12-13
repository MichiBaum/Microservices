package com.michibaum.authentication_service.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "authentication.jwt")
data class AuthenticationJwtProperties(
    val accessTokenExpiration: Duration = Duration.ofMinutes(15),
    val refreshTokenExpiration: Duration = Duration.ofDays(30),
    val internalTokenExpiration: Duration = Duration.ofMinutes(5),
    val refreshReuseGracePeriod: Duration = Duration.ofSeconds(10),
    val publicKeyBase64: String = "",
    val privateKeyBase64: String = ""
)
