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
import org.springframework.transaction.support.TransactionOperations
import java.security.MessageDigest
import java.time.Clock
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
    private val userDetailsResolver: UserDetailsResolver,
    private val jwtProperties: AuthenticationJwtProperties = AuthenticationJwtProperties(),
    private val clock: Clock = Clock.systemUTC(),
    private val transactionOperations: TransactionOperations = TransactionOperations.withoutTransaction()
) {

    companion object {
        private val logger = LoggerFactory.getLogger(RefreshTokenService::class.java)
        private const val MAX_GRACE_HOPS = 5
    }

    private sealed interface PreCheckResult {
        data class Ready(val userId: String) : PreCheckResult
        data object Unauthorized : PreCheckResult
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
        val issuedAtMillis = nowInstant.toEpochMilli()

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
            issuedAtMillis = issuedAtMillis,
            expiresAt = LocalDateTime.ofInstant(expiresAtInstant, ZoneOffset.UTC),
            createdAt = LocalDateTime.ofInstant(nowInstant, ZoneOffset.UTC)
        )
        refreshTokenRepository.save(entity)
        return rawRefreshToken
    }

    @Observed(name = "refresh-token.rotate")
    fun refresh(rawRefreshToken: String): RefreshResult {
        val verifiedJwt = authenticationService.validateRefreshToken(rawRefreshToken)
            ?: return RefreshResult.Unauthorized

        val jti = runCatching { UUID.fromString(verifiedJwt.id) }.getOrNull()
            ?: return RefreshResult.Unauthorized

        val incomingHash = sha256Hex(rawRefreshToken)

        // Phase 1: Fast DB validation/compromise check. Releases DB row locks and connection before remote HTTP call.
        val preCheck = transactionOperations.execute {
            val nowUtc = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
            val entity = refreshTokenRepository.findByIdForUpdate(jti)
                ?: return@execute PreCheckResult.Unauthorized

            if (!constantTimeEquals(entity.tokenHash, incomingHash)) {
                logger.warn("Refresh token hash mismatch for familyId={}; revoking family", entity.familyId)
                refreshTokenRepository.revokeAllByFamilyId(entity.familyId, nowUtc)
                return@execute PreCheckResult.Unauthorized
            }

            if (!entity.expiresAt.isAfter(nowUtc)) {
                return@execute PreCheckResult.Unauthorized
            }

            val activeEntity = resolveActiveHeadForRotation(entity, nowUtc)
                ?: return@execute PreCheckResult.Unauthorized

            val credentials = userCredentialsRepository.findByUserId(activeEntity.userId)
            if (credentials == null || !credentials.enabled) {
                activeEntity.revokedAt = nowUtc
                refreshTokenRepository.save(activeEntity)
                return@execute PreCheckResult.Unauthorized
            }

            PreCheckResult.Ready(credentials.userId)
        }

        val userIdToResolve = when (preCheck) {
            is PreCheckResult.Ready -> preCheck.userId
            PreCheckResult.Unauthorized -> return RefreshResult.Unauthorized
        }

        // Phase 2: Remote Feign call outside any DB transaction or row lock.
        val lookupResult = userDetailsResolver.resolve(userIdToResolve)
        if (lookupResult is UserDetailsLookupResult.ServiceUnavailable) {
            return RefreshResult.ServiceUnavailable
        }
        val resolvedUserDetails = (lookupResult as? UserDetailsLookupResult.Found)?.userDetails

        // Phase 3: Tight atomic rotation transaction under pessimistic lock.
        return transactionOperations.execute {
            val nowInstant = clock.instant()
            val nowUtc = LocalDateTime.ofInstant(nowInstant, ZoneOffset.UTC)

            val entity = refreshTokenRepository.findByIdForUpdate(jti)
                ?: return@execute RefreshResult.Unauthorized

            if (!constantTimeEquals(entity.tokenHash, incomingHash) || !entity.expiresAt.isAfter(nowUtc)) {
                return@execute RefreshResult.Unauthorized
            }

            val activeEntityToRotate = resolveActiveHeadForRotation(entity, nowUtc)
                ?: return@execute RefreshResult.Unauthorized

            val credentials = userCredentialsRepository.findByUserId(activeEntityToRotate.userId)
            if (credentials == null || !credentials.enabled || resolvedUserDetails == null) {
                activeEntityToRotate.revokedAt = nowUtc
                refreshTokenRepository.save(activeEntityToRotate)
                return@execute RefreshResult.Unauthorized
            }

            val incomingClaimMillis = verifiedJwt.getClaim(JwtClaimConstants.ISSUED_AT_MS_CLAIM).asLong()
                ?: verifiedJwt.issuedAtAsInstant?.toEpochMilli()
                ?: 0L
            val previousIssuedAtMillis = maxOf(activeEntityToRotate.issuedAtMillis, incomingClaimMillis)
            val nextIssuedAtMillis = maxOf(nowInstant.toEpochMilli(), previousIssuedAtMillis + 1L)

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
                issuedAtMillis = nextIssuedAtMillis,
                expiresAt = LocalDateTime.ofInstant(expiresAtInstant, ZoneOffset.UTC),
                createdAt = nowUtc
            )
            refreshTokenRepository.save(rotatedEntity)

            val newAccessToken = authenticationService.generateAccessToken(resolvedUserDetails, credentials.username, nowInstant)
            RefreshResult.Success(
                AuthenticationResponse(
                    username = credentials.username,
                    accessToken = newAccessToken,
                    refreshToken = newRefreshToken
                )
            )
        }
    }

    private fun resolveActiveHeadForRotation(entity: RefreshTokenEntity, nowUtc: LocalDateTime): RefreshTokenEntity? {
        val initialRevokedAt = entity.revokedAt ?: return entity
        val initialReplacementId = entity.replacedById ?: return null

        val graceDeadline = initialRevokedAt.plus(jwtProperties.refreshReuseGracePeriod)
        if (!nowUtc.isBefore(graceDeadline)) {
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
