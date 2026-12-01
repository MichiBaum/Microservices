package com.michibaum.authentication_service.app.token

import com.michibaum.authentication_service.app.authentication.AuthenticationService
import com.michibaum.authentication_service.app.basic_authentication.AuthenticationResponse
import com.michibaum.authentication_service.config.AuthenticationJwtProperties
import com.michibaum.authentication_service.database.RefreshTokenEntity
import com.michibaum.authentication_service.database.RefreshTokenRepository
import com.michibaum.authentication_service.database.UserCredentialsRepository
import com.michibaum.usermanagement_library.UserDetailsDto
import com.michibaum.usermanagement_library.UsermanagementClient
import feign.FeignException
import io.micrometer.observation.annotation.Observed
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Lazy
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.HexFormat
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface RefreshResult {
    data class Success(val response: AuthenticationResponse) : RefreshResult
    data object Unauthorized : RefreshResult
    data object ServiceUnavailable : RefreshResult
}

@Service
class RefreshTokenService(
    private val authenticationService: AuthenticationService,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val userCredentialsRepository: UserCredentialsRepository,
    @Lazy private val usermanagementClient: UsermanagementClient,
    private val jwtProperties: AuthenticationJwtProperties = AuthenticationJwtProperties(),
    private val clock: Clock = Clock.systemUTC()
) {

    companion object {
        private val logger = LoggerFactory.getLogger(RefreshTokenService::class.java)
    }

    @Transactional
    @Observed(name = "refresh-token.issue")
    fun issueRefreshToken(
        userId: String,
        username: String,
        familyId: UUID = UUID.randomUUID()
    ): String {
        val nowInstant = clock.instant()
        val expiresAtInstant = nowInstant.plus(jwtProperties.refreshTokenExpiration)
        val jti = UUID.randomUUID()

        val rawRefreshToken = authenticationService.generateRefreshToken(
            userId = userId,
            username = username,
            jti = jti,
            issuedAt = nowInstant,
            expiresAt = expiresAtInstant
        )

        val entity = RefreshTokenEntity(
            id = jti,
            tokenHash = sha256Hex(rawRefreshToken),
            familyId = familyId,
            userId = userId,
            username = username,
            expiresAt = LocalDateTime.ofInstant(expiresAtInstant, ZoneOffset.UTC),
            createdAt = LocalDateTime.ofInstant(nowInstant, ZoneOffset.UTC)
        )
        refreshTokenRepository.save(entity)
        return rawRefreshToken
    }

    @Transactional
    @Observed(name = "refresh-token.rotate")
    fun refresh(rawRefreshToken: String): RefreshResult {
        val verifiedJwt = authenticationService.validateRefreshToken(rawRefreshToken)
            ?: return RefreshResult.Unauthorized

        val jti = runCatching { UUID.fromString(verifiedJwt.id) }.getOrNull()
            ?: return RefreshResult.Unauthorized

        val nowInstant = clock.instant()
        val nowUtc = LocalDateTime.ofInstant(nowInstant, ZoneOffset.UTC)
        val incomingHash = sha256Hex(rawRefreshToken)

        val entity = refreshTokenRepository.findByIdForUpdate(jti)
            ?: return RefreshResult.Unauthorized

        if (!constantTimeEquals(entity.tokenHash, incomingHash)) {
            logger.warn("Refresh token hash mismatch for familyId={}; revoking family", entity.familyId)
            refreshTokenRepository.revokeAllByFamilyId(entity.familyId, nowUtc)
            return RefreshResult.Unauthorized
        }

        if (!entity.expiresAt.isAfter(nowUtc)) {
            return RefreshResult.Unauthorized
        }

        val activeEntityToRotate: RefreshTokenEntity = if (entity.revokedAt != null) {
            val replacementId = entity.replacedById
            val withinGraceWindow = replacementId != null &&
                nowUtc.isBefore(entity.revokedAt!!.plus(jwtProperties.refreshReuseGracePeriod))

            if (!withinGraceWindow) {
                if (replacementId != null) {
                    logger.warn("Detected refresh token replay outside grace period for familyId={}; revoking family", entity.familyId)
                    refreshTokenRepository.revokeAllByFamilyId(entity.familyId, nowUtc)
                }
                return RefreshResult.Unauthorized
            }

            val currentHead = refreshTokenRepository.findByIdForUpdate(replacementId)
            if (currentHead == null || currentHead.revokedAt != null || !currentHead.expiresAt.isAfter(nowUtc)) {
                return RefreshResult.Unauthorized
            }
            currentHead
        } else {
            entity
        }

        val credentials = userCredentialsRepository.findByUserId(activeEntityToRotate.userId)
        if (credentials == null || !credentials.enabled) {
            activeEntityToRotate.revokedAt = nowUtc
            refreshTokenRepository.save(activeEntityToRotate)
            return RefreshResult.Unauthorized
        }

        val userDetailsDto: UserDetailsDto? = try {
            usermanagementClient.getUserDetailsById(credentials.userId)
        } catch (ex: FeignException.NotFound) {
            logger.warn("User profile not found in usermanagement-service during token refresh")
            null
        } catch (ex: FeignException) {
            logger.error("Error communicating with usermanagement-service during refresh: ${ex.message}")
            return RefreshResult.ServiceUnavailable
        } catch (ex: Exception) {
            logger.error("Unexpected error retrieving user details during refresh: ${ex.message}")
            return RefreshResult.ServiceUnavailable
        }

        if (userDetailsDto == null) {
            activeEntityToRotate.revokedAt = nowUtc
            refreshTokenRepository.save(activeEntityToRotate)
            return RefreshResult.Unauthorized
        }

        val nextJti = UUID.randomUUID()
        val expiresAtInstant = nowInstant.plus(jwtProperties.refreshTokenExpiration)
        val newRefreshToken = authenticationService.generateRefreshToken(
            userId = credentials.userId,
            username = credentials.username,
            jti = nextJti,
            issuedAt = nowInstant,
            expiresAt = expiresAtInstant
        )

        activeEntityToRotate.revokedAt = nowUtc
        activeEntityToRotate.replacedById = nextJti
        refreshTokenRepository.save(activeEntityToRotate)

        val rotatedEntity = RefreshTokenEntity(
            id = nextJti,
            tokenHash = sha256Hex(newRefreshToken),
            familyId = activeEntityToRotate.familyId,
            userId = credentials.userId,
            username = credentials.username,
            expiresAt = LocalDateTime.ofInstant(expiresAtInstant, ZoneOffset.UTC),
            createdAt = nowUtc
        )
        refreshTokenRepository.save(rotatedEntity)

        val newAccessToken = authenticationService.generateAccessToken(userDetailsDto, credentials.username, nowInstant)
        return RefreshResult.Success(
            AuthenticationResponse(
                username = credentials.username,
                accessToken = newAccessToken,
                refreshToken = newRefreshToken
            )
        )
    }

    @Transactional
    @Observed(name = "refresh-token.logout")
    fun logout(rawRefreshToken: String) {
        val decoded = authenticationService.decodeRefreshTokenIgnoringExpiration(rawRefreshToken) ?: return
        val jti = runCatching { UUID.fromString(decoded.id) }.getOrNull() ?: return
        val incomingHash = sha256Hex(rawRefreshToken)
        val entity = refreshTokenRepository.findById(jti).orElse(null) ?: return

        if (constantTimeEquals(entity.tokenHash, incomingHash)) {
            val nowUtc = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
            refreshTokenRepository.revokeAllByFamilyId(entity.familyId, nowUtc)
        }
    }

    @Transactional
    @Observed(name = "refresh-token.revoke-user")
    fun revokeAllForUser(userId: String) {
        val nowUtc = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        refreshTokenRepository.revokeAllByUserId(userId, nowUtc)
    }

    @Transactional
    @Observed(name = "refresh-token.cleanup")
    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS)
    fun cleanupExpiredTokens() {
        val nowUtc = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        val deleted = refreshTokenRepository.deleteAllExpiredBefore(nowUtc)
        if (deleted > 0) {
            logger.info("Cleaned up {} expired refresh token(s)", deleted)
        }
    }

    internal fun sha256Hex(rawToken: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(rawToken.toByteArray(Charsets.UTF_8))
        return HexFormat.of().formatHex(digest)
    }

    private fun constantTimeEquals(expected: String, actual: String): Boolean {
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            actual.toByteArray(Charsets.UTF_8)
        )
    }
}
