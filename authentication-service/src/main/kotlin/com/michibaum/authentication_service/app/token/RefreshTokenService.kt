package com.michibaum.authentication_service.app.token

import com.michibaum.authentication_library.JwtClaimConstants
import com.michibaum.authentication_service.app.authentication.AuthenticationResponse
import com.michibaum.authentication_service.app.authentication.AuthenticationService
import com.michibaum.authentication_service.app.authentication.UserDetailsLookupResult
import com.michibaum.authentication_service.app.authentication.UserDetailsResolver
import com.michibaum.authentication_service.config.AuthenticationJwtProperties
import com.michibaum.authentication_service.database.RefreshTokenEntity
import com.michibaum.authentication_service.database.RefreshTokenRepository
import com.michibaum.authentication_service.database.UserCredentialsRepository
import io.micrometer.observation.annotation.Observed
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.HexFormat
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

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
    private val userDetailsResolver: UserDetailsResolver,
    private val jwtProperties: AuthenticationJwtProperties = AuthenticationJwtProperties(),
    private val clock: Clock = Clock.systemUTC()
) {

    companion object {
        private val logger = LoggerFactory.getLogger(RefreshTokenService::class.java)
        private const val MAX_GRACE_HOPS = 5
    }

    private val lastIssuedAtMillis = AtomicLong(0L)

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
        val issuedAtMillis = nextMonotonicIssuedAtMillis(nowInstant.toEpochMilli(), 0L)

        val rawRefreshToken = authenticationService.generateRefreshToken(
            userId = userId,
            username = username,
            jti = jti,
            issuedAt = nowInstant,
            expiresAt = expiresAtInstant,
            issuedAtMillis = issuedAtMillis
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

        val activeEntityToRotate = resolveActiveHeadForRotation(entity, nowUtc)
            ?: return RefreshResult.Unauthorized

        val credentials = userCredentialsRepository.findByUserId(activeEntityToRotate.userId)
        if (credentials == null || !credentials.enabled) {
            activeEntityToRotate.revokedAt = nowUtc
            refreshTokenRepository.save(activeEntityToRotate)
            return RefreshResult.Unauthorized
        }

        val userDetailsDto = when (val lookup = userDetailsResolver.resolve(credentials.userId)) {
            is UserDetailsLookupResult.Found -> lookup.userDetails
            UserDetailsLookupResult.NotFound -> {
                activeEntityToRotate.revokedAt = nowUtc
                refreshTokenRepository.save(activeEntityToRotate)
                return RefreshResult.Unauthorized
            }
            UserDetailsLookupResult.ServiceUnavailable -> return RefreshResult.ServiceUnavailable
        }

        val previousIssuedAtMillis = verifiedJwt.getClaim(JwtClaimConstants.ISSUED_AT_MS_CLAIM).asLong()
            ?: verifiedJwt.issuedAtAsInstant?.toEpochMilli()
            ?: 0L
        val nextIssuedAtMillis = nextMonotonicIssuedAtMillis(nowInstant.toEpochMilli(), previousIssuedAtMillis)

        val nextJti = UUID.randomUUID()
        val expiresAtInstant = nowInstant.plus(jwtProperties.refreshTokenExpiration)
        val newRefreshToken = authenticationService.generateRefreshToken(
            userId = credentials.userId,
            username = credentials.username,
            jti = nextJti,
            issuedAt = nowInstant,
            expiresAt = expiresAtInstant,
            issuedAtMillis = nextIssuedAtMillis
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

    private fun resolveActiveHeadForRotation(entity: RefreshTokenEntity, nowUtc: LocalDateTime): RefreshTokenEntity? {
        val initialRevokedAt = entity.revokedAt ?: return entity
        val initialReplacementId = entity.replacedById ?: return null

        if (!nowUtc.isBefore(initialRevokedAt.plus(jwtProperties.refreshReuseGracePeriod))) {
            logger.warn("Detected refresh token replay outside grace period for familyId={}; revoking family", entity.familyId)
            refreshTokenRepository.revokeAllByFamilyId(entity.familyId, nowUtc)
            return null
        }

        var nextId: UUID? = initialReplacementId
        var hops = 0
        while (nextId != null && hops < MAX_GRACE_HOPS) {
            hops++
            val candidate = refreshTokenRepository.findByIdForUpdate(nextId) ?: return null
            if (candidate.familyId != entity.familyId || !candidate.expiresAt.isAfter(nowUtc)) {
                return null
            }
            val candidateRevokedAt = candidate.revokedAt ?: return candidate
            val candidateReplacedBy = candidate.replacedById
            if (candidateReplacedBy == null ||
                !nowUtc.isBefore(candidateRevokedAt.plus(jwtProperties.refreshReuseGracePeriod))
            ) {
                return null
            }
            nextId = candidateReplacedBy
        }
        return null
    }

    private fun nextMonotonicIssuedAtMillis(nowMillis: Long, previousMillis: Long): Long {
        val minTarget = maxOf(nowMillis, previousMillis + 1L)
        return lastIssuedAtMillis.updateAndGet { prev -> maxOf(minTarget, prev + 1L) }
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
