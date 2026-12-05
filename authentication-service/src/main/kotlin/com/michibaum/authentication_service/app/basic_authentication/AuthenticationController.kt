package com.michibaum.authentication_service.app.basic_authentication

import com.michibaum.authentication_library.AuthenticationEndpoints
import com.michibaum.authentication_library.PublicKeyDto
import com.michibaum.authentication_library.public_endpoints.PublicEndpoint
import com.michibaum.authentication_service.app.authentication.AuthenticationResponse
import com.michibaum.authentication_service.app.authentication.AuthenticationService
import com.michibaum.authentication_service.app.authentication.UserDetailsLookupResult
import com.michibaum.authentication_service.app.authentication.UserDetailsResolver
import com.michibaum.authentication_service.app.token.RefreshTokenService
import com.michibaum.authentication_service.database.UserCredentialsRepository
import io.micrometer.observation.annotation.Observed
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@RestController
class AuthenticationController(
    private val authenticationService: AuthenticationService,
    private val refreshTokenService: RefreshTokenService,
    private val userDetailsResolver: UserDetailsResolver,
    private val authenticationAttemptService: AuthenticationAttemptService,
    private val userCredentialsRepository: UserCredentialsRepository,
    private val passwordEncoder: PasswordEncoder
) : AuthenticationEndpoints {

    companion object {
        const val DUMMY_PASSWORD_HASH = "\$2a\$10\$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"
    }

    @Observed(name = "basic-authentication")
    @PublicEndpoint
    @PostMapping(value = ["/api/basic-authentication/authenticate"])
    fun authenticate(@RequestBody authenticationDto: AuthenticationDto): ResponseEntity<AuthenticationResponse> {
        val errors = AuthenticationDtoValidator.validate(authenticationDto)
        if (errors.isNotEmpty())
            return ResponseEntity.badRequest().build()

        val authenticationAttempt = authenticationAttemptService.createAttempt(authenticationDto.username)

        val credentials = userCredentialsRepository.findByUsername(authenticationDto.username)
        if (credentials == null) {
            passwordEncoder.matches(authenticationDto.password, DUMMY_PASSWORD_HASH)
            authenticationAttemptService.attemptFailed(authenticationAttempt)
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        }
        
        val passwordsMatch = passwordEncoder.matches(authenticationDto.password, credentials.passwordHash)
        if (!credentials.enabled || !passwordsMatch) {
            authenticationAttemptService.attemptFailed(authenticationAttempt)
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        }

        val userDetailsDto = when (val lookup = userDetailsResolver.resolve(credentials.userId)) {
            is UserDetailsLookupResult.Found -> lookup.userDetails
            UserDetailsLookupResult.NotFound -> {
                authenticationAttemptService.attemptFailed(authenticationAttempt)
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
            }
            UserDetailsLookupResult.ServiceUnavailable -> {
                authenticationAttemptService.attemptFailed(authenticationAttempt)
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
            }
        }

        val accessToken = authenticationService.generateAccessToken(userDetailsDto, credentials.username)
        val refreshToken = refreshTokenService.issueRefreshToken(userDetailsDto.id, credentials.username)

        authenticationAttemptService.attemptSuccessful(authenticationAttempt, userDetailsDto.id)
        val responseBody = AuthenticationResponse(credentials.username, accessToken, refreshToken)
        return ResponseEntity.ok()
            .body(responseBody)
    }

    override fun publicKey(): PublicKeyDto {
        return authenticationService.publicKey
    }
}