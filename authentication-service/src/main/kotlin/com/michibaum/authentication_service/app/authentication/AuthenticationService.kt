package com.michibaum.authentication_service.app.authentication

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.JWTVerificationException
import com.auth0.jwt.interfaces.DecodedJWT
import com.michibaum.authentication_library.JwtClaimConstants
import com.michibaum.authentication_library.PublicKeyDto
import com.michibaum.authentication_service.config.AuthenticationJwtProperties
import com.michibaum.permission_library.Permissions
import com.michibaum.usermanagement_library.UserDetailsDto
import org.springframework.stereotype.Service
import java.security.KeyPair
import java.time.Instant
import java.util.UUID

@Service
class AuthenticationService(
    private val keyPair: KeyPair,
    private val algorithm: Algorithm,
    private val jwtProperties: AuthenticationJwtProperties = AuthenticationJwtProperties()
) {

    val publicKey: PublicKeyDto
        get() = PublicKeyDto(
            keyPair.public.algorithm,
            keyPair.public.encoded
        )

    fun generateAccessToken(userDetails: UserDetailsDto, username: String, now: Instant = Instant.now()): String {
        return JWT.create()
            .withHeader(jwsHeaders())
            .withJWTId(UUID.randomUUID().toString())
            .withIssuer(JwtClaimConstants.ISSUER)
            .withSubject(username)
            .withIssuedAt(now)
            .withExpiresAt(now.plus(jwtProperties.accessTokenExpiration))
            .withClaim(JwtClaimConstants.USER_ID_CLAIM, userDetails.id)
            .withClaim(JwtClaimConstants.TOKEN_TYPE_CLAIM, JwtClaimConstants.TOKEN_TYPE_ACCESS)
            .withArrayClaim(JwtClaimConstants.PERMISSIONS_CLAIM, userDetails.permissions.toTypedArray())
            .sign(algorithm)
    }

    fun generateJWS(userDetails: UserDetailsDto, username: String): String =
        generateAccessToken(userDetails, username)

    fun generateRefreshToken(
        userId: String,
        username: String,
        jti: UUID,
        issuedAt: Instant = Instant.now(),
        expiresAt: Instant = issuedAt.plus(jwtProperties.refreshTokenExpiration),
        issuedAtMillis: Long = issuedAt.toEpochMilli()
    ): String {
        return JWT.create()
            .withHeader(jwsHeaders())
            .withJWTId(jti.toString())
            .withIssuer(JwtClaimConstants.ISSUER)
            .withSubject(username)
            .withIssuedAt(issuedAt)
            .withExpiresAt(expiresAt)
            .withClaim(JwtClaimConstants.USER_ID_CLAIM, userId)
            .withClaim(JwtClaimConstants.TOKEN_TYPE_CLAIM, JwtClaimConstants.TOKEN_TYPE_REFRESH)
            .withClaim(JwtClaimConstants.ISSUED_AT_MS_CLAIM, issuedAtMillis)
            .sign(algorithm)
    }

    fun validateRefreshToken(token: String): DecodedJWT? {
        return try {
            val verified = JWT.require(algorithm)
                .withIssuer(JwtClaimConstants.ISSUER)
                .withClaim(JwtClaimConstants.TOKEN_TYPE_CLAIM, JwtClaimConstants.TOKEN_TYPE_REFRESH)
                .build()
                .verify(token)
            val userId = verified.getClaim(JwtClaimConstants.USER_ID_CLAIM).asString()
            if (verified.id.isNullOrBlank() || userId.isNullOrBlank() || verified.subject.isNullOrBlank()) {
                null
            } else {
                verified
            }
        } catch (_: JWTVerificationException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun decodeRefreshTokenIgnoringExpiration(token: String): DecodedJWT? {
        return try {
            validateRefreshToken(token)
                ?: run {
                    // Verify signature and issuer without expiration window for logout cleanup
                    val decoded = JWT.decode(token)
                    algorithm.verify(decoded)
                    val userId = decoded.getClaim(JwtClaimConstants.USER_ID_CLAIM).asString()
                    if (decoded.issuer == JwtClaimConstants.ISSUER &&
                        decoded.getClaim(JwtClaimConstants.TOKEN_TYPE_CLAIM).asString() == JwtClaimConstants.TOKEN_TYPE_REFRESH &&
                        !decoded.id.isNullOrBlank() &&
                        !userId.isNullOrBlank() &&
                        !decoded.subject.isNullOrBlank()
                    ) {
                        decoded
                    } else {
                        null
                    }
                }
        } catch (_: JWTVerificationException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun generateInternalServiceJWS(now: Instant = Instant.now()): String {
        return JWT.create()
            .withHeader(jwsHeaders())
            .withJWTId(UUID.randomUUID().toString())
            .withIssuer(JwtClaimConstants.ISSUER)
            .withSubject(JwtClaimConstants.ISSUER)
            .withIssuedAt(now)
            .withExpiresAt(now.plus(jwtProperties.internalTokenExpiration))
            .withClaim(JwtClaimConstants.USER_ID_CLAIM, JwtClaimConstants.ISSUER)
            .withClaim(JwtClaimConstants.TOKEN_TYPE_CLAIM, JwtClaimConstants.TOKEN_TYPE_SERVICE)
            .withArrayClaim(JwtClaimConstants.PERMISSIONS_CLAIM, arrayOf(Permissions.AUTHENTICATION_SERVICE.name))
            .sign(algorithm)
    }

    private fun jwsHeaders(): Map<String, String?> {
        return mapOf(Pair("alg", keyPair.public.algorithm))
    }

}