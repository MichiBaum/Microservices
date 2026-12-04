package com.michibaum.admin_service.app.hosttech

import com.michibaum.admin_service.app.hosttech.dto.AcmeCleanupResultDto
import com.michibaum.admin_service.app.hosttech.dto.HosttechErrorResponseDto
import com.michibaum.admin_service.app.hosttech.dto.HosttechTokenStatusDto
import com.michibaum.admin_service.app.hosttech.dto.SaveHosttechTokenRequestDto
import com.michibaum.admin_service.app.hosttech.dto.ZoneDto
import com.michibaum.admin_service.app.hosttech.dto.toDto
import com.michibaum.authentication_library.security.jwt.JwtAuthentication
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/hosttech")
class HosttechRestController(
    private val hosttechDomainService: HosttechDomainService,
    private val hosttechTokenStore: HosttechTokenStore
) {
    private val logger = LoggerFactory.getLogger(HosttechRestController::class.java)

    @GetMapping("/token/status")
    fun tokenStatus(authentication: Authentication?): HosttechTokenStatusDto {
        val userId = requireUserId(authentication)
        return HosttechTokenStatusDto(configured = hosttechTokenStore.isConfigured(userId))
    }

    @PutMapping("/token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun saveToken(
        authentication: Authentication?,
        @Valid @RequestBody request: SaveHosttechTokenRequestDto
    ) {
        val userId = requireUserId(authentication)
        hosttechDomainService.verifyAndSaveToken(userId, request.token)
    }

    @DeleteMapping("/token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeToken(authentication: Authentication?) {
        val userId = requireUserId(authentication)
        hosttechTokenStore.remove(userId)
        logger.info("Removed Hosttech API token for userId={}", userId)
    }

    @GetMapping("/zones")
    fun allZones(authentication: Authentication?): List<ZoneDto> {
        val userId = requireUserId(authentication)
        return hosttechDomainService.getAllZonesForUser(userId).map { zone ->
            zone.toDto()
        }
    }

    @PostMapping("/remove-acme-challenge-records")
    fun removeAllAcmeChallengeRecords(authentication: Authentication?): AcmeCleanupResultDto {
        val userId = requireUserId(authentication)
        return hosttechDomainService.removeAllAcmeChallengeRecordsForUser(userId)
    }

    @ExceptionHandler(MissingHosttechTokenException::class)
    @ResponseStatus(HttpStatus.PRECONDITION_REQUIRED)
    fun handleMissingToken(ex: MissingHosttechTokenException): HosttechErrorResponseDto =
        HosttechErrorResponseDto(
            code = "HOSTTECH_TOKEN_REQUIRED",
            message = ex.message ?: "No Hosttech API token is configured for the current user."
        )

    @ExceptionHandler(InvalidHosttechTokenException::class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    fun handleInvalidToken(ex: InvalidHosttechTokenException): HosttechErrorResponseDto =
        HosttechErrorResponseDto(
            code = "INVALID_HOSTTECH_TOKEN",
            message = ex.message ?: "Invalid Hosttech API token."
        )

    @ExceptionHandler(UpstreamHosttechException::class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    fun handleUpstreamError(ex: UpstreamHosttechException): HosttechErrorResponseDto {
        logger.warn("Upstream Hosttech API error (status={}): {}", ex.upstreamStatus, ex.message, ex)
        return HosttechErrorResponseDto(
            code = "HOSTTECH_UPSTREAM_ERROR",
            message = ex.message ?: "Hosttech API request failed."
        )
    }

    private fun requireUserId(authentication: Authentication?): String =
        (authentication as? JwtAuthentication)
            ?.getUserIdOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing userId claim in authentication token")
}
