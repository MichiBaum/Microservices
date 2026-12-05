package com.michibaum.authentication_service.app.token

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class RefreshTokenRequest(
    @field:NotBlank(message = "refreshToken must not be blank")
    @field:Size(max = 4096, message = "refreshToken exceeds maximum length")
    val refreshToken: String
)

data class LogoutRequest(
    @field:NotBlank(message = "refreshToken must not be blank")
    @field:Size(max = 4096, message = "refreshToken exceeds maximum length")
    val refreshToken: String
)
