package com.michibaum.authentication_library

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant

class BaseJwsValidatorUT {

    private val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val publicKey = keyPair.public as RSAPublicKey
    private val privateKey = keyPair.private as RSAPrivateKey
    private val algorithm = Algorithm.RSA256(publicKey, privateKey)
    private val validator = JwsValidator()

    @Test
    fun `should accept signed access token`() {
        val token = JWT.create()
            .withIssuer("authentication-service")
            .withSubject("alice")
            .withClaim("userId", "user-1")
            .withClaim("token_type", "access")
            .withExpiresAt(Instant.now().plusSeconds(900))
            .sign(algorithm)

        val result = validator.validate(token, publicKey)

        assertInstanceOf(JwsValidationSuccess::class.java, result)
    }

    @Test
    fun `should reject signed refresh token when used as access token`() {
        val refreshToken = JWT.create()
            .withIssuer("authentication-service")
            .withSubject("alice")
            .withClaim("userId", "user-1")
            .withClaim("token_type", "refresh")
            .withExpiresAt(Instant.now().plusSeconds(86400))
            .sign(algorithm)

        val result = validator.validate(refreshToken, publicKey)

        assertInstanceOf(JwsValidationFailed::class.java, result)
    }

    @Test
    fun `should accept legacy or test token without token_type claim`() {
        val legacyToken = JWT.create()
            .withIssuer("authentication-service")
            .withSubject("alice")
            .withClaim("userId", "user-1")
            .withExpiresAt(Instant.now().plusSeconds(900))
            .sign(algorithm)

        val result = validator.validate(legacyToken, publicKey)

        assertInstanceOf(JwsValidationSuccess::class.java, result)
    }
}
