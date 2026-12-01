package com.michibaum.authentication_service.app.token

import jakarta.validation.constraints.NotBlank

data class RefreshTokenRequest(
    @field:NotBlank(message = "refreshToken must not be blank")
    val refreshToken: String
)

data class LogoutRequest(
    @field:NotBlank(message = "refreshToken must not be blank")
    val refreshToken: String
)
