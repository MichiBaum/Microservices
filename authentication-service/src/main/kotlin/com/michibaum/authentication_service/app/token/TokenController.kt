package com.michibaum.authentication_service.app.token

import com.michibaum.authentication_library.public_endpoints.PublicEndpoint
import com.michibaum.authentication_service.app.basic_authentication.AuthenticationResponse
import io.micrometer.observation.annotation.Observed
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@RestController
class TokenController(
    private val refreshTokenService: RefreshTokenService
) {

    @Observed(name = "token-refresh")
    @PublicEndpoint
    @PostMapping(value = ["/api/auth/refresh"])
    fun refresh(@Valid @RequestBody request: RefreshTokenRequest): ResponseEntity<AuthenticationResponse> {
        return when (val result = refreshTokenService.refresh(request.refreshToken)) {
            is RefreshResult.Success -> ResponseEntity.ok(result.response)
            RefreshResult.Unauthorized -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
            RefreshResult.ServiceUnavailable -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
        }
    }

    @Observed(name = "token-logout")
    @PublicEndpoint
    @PostMapping(value = ["/api/auth/logout"])
    fun logout(@Valid @RequestBody request: LogoutRequest): ResponseEntity<Void> {
        refreshTokenService.logout(request.refreshToken)
        return ResponseEntity.noContent().build()
    }
}
