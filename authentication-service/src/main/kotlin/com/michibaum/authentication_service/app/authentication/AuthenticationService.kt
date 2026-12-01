package com.michibaum.authentication_service.app.authentication

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.JWTVerificationException
import com.auth0.jwt.exceptions.TokenExpiredException
import com.auth0.jwt.interfaces.DecodedJWT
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

    companion object {
        const val ISSUER = "authentication-service"
        const val TOKEN_TYPE_CLAIM = "token_type"
        const val TOKEN_TYPE_ACCESS = "access"
        const val TOKEN_TYPE_REFRESH = "refresh"
        const val TOKEN_TYPE_SERVICE = "service"
    }

    val publicKey: PublicKeyDto
        get() = PublicKeyDto(
            keyPair.public.algorithm,
            keyPair.public.encoded
        )

    fun generateAccessToken(userDetails: UserDetailsDto, username: String, now: Instant = Instant.now()): String {
        return JWT.create()
            .withHeader(jwsHeaders())
            .withJWTId(UUID.randomUUID().toString())
            .withIssuer(ISSUER)
            .withSubject(username)
            .withIssuedAt(now)
            .withExpiresAt(now.plus(jwtProperties.accessTokenExpiration))
            .withClaim("userId", userDetails.id)
            .withClaim(TOKEN_TYPE_CLAIM, TOKEN_TYPE_ACCESS)
            .withArrayClaim("permissions", userDetails.permissions.toTypedArray())
            .sign(algorithm)
    }

    fun generateJWS(userDetails: UserDetailsDto, username: String): String =
        generateAccessToken(userDetails, username)

    fun generateRefreshToken(
        userId: String,
        username: String,
        jti: UUID,
        issuedAt: Instant = Instant.now(),
        expiresAt: Instant = issuedAt.plus(jwtProperties.refreshTokenExpiration)
    ): String {
        return JWT.create()
            .withHeader(jwsHeaders())
            .withJWTId(jti.toString())
            .withIssuer(ISSUER)
            .withSubject(username)
            .withIssuedAt(issuedAt)
            .withExpiresAt(expiresAt)
            .withClaim("userId", userId)
            .withClaim(TOKEN_TYPE_CLAIM, TOKEN_TYPE_REFRESH)
            .sign(algorithm)
    }

    fun validateRefreshToken(token: String): DecodedJWT? {
        return try {
            val verified = JWT.require(algorithm)
                .withIssuer(ISSUER)
                .withClaim(TOKEN_TYPE_CLAIM, TOKEN_TYPE_REFRESH)
                .build()
                .verify(token)
            val userId = verified.getClaim("userId").asString()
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
                    if (decoded.issuer == ISSUER && decoded.getClaim(TOKEN_TYPE_CLAIM).asString() == TOKEN_TYPE_REFRESH) {
                        decoded
                    } else {
                        null
                    }
                }
        } catch (_: TokenExpiredException) {
            null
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
            .withIssuer(ISSUER)
            .withSubject(ISSUER)
            .withIssuedAt(now)
            .withExpiresAt(now.plus(jwtProperties.internalTokenExpiration))
            .withClaim("userId", ISSUER)
            .withClaim(TOKEN_TYPE_CLAIM, TOKEN_TYPE_SERVICE)
            .withArrayClaim("permissions", arrayOf(Permissions.AUTHENTICATION_SERVICE.name))
            .sign(algorithm)
    }

    private fun jwsHeaders(): Map<String, String?> {
        return mapOf(Pair("alg", keyPair.public.algorithm))
    }

}