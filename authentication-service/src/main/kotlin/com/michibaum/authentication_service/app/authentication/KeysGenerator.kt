package com.michibaum.authentication_service.app.authentication

import com.auth0.jwt.algorithms.Algorithm
import com.michibaum.authentication_service.config.AuthenticationJwtProperties
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.InvalidKeySpecException
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

@Configuration
@EnableConfigurationProperties(AuthenticationJwtProperties::class)
class KeysGenerator {

    companion object {
        private val logger = LoggerFactory.getLogger(KeysGenerator::class.java)
        private const val MIN_RSA_KEY_BITS = 2048
        private val PEM_HEADER_FOOTER_REGEX = Regex("-----BEGIN [^-]+-----|-----END [^-]+-----")
    }

    @Bean
    fun keyPair(jwtProperties: AuthenticationJwtProperties = AuthenticationJwtProperties()): KeyPair {
        val rawPublic = jwtProperties.publicKeyBase64.trim()
        val rawPrivate = jwtProperties.privateKeyBase64.trim()
        val hasPublic = rawPublic.isNotBlank()
        val hasPrivate = rawPrivate.isNotBlank()

        if (hasPublic != hasPrivate) {
            throw IllegalStateException(
                "Both 'authentication.jwt.public-key-base64' and 'authentication.jwt.private-key-base64' must be configured together, or both left blank."
            )
        }

        if (hasPublic && hasPrivate) {
            val [publicKey, privateKey] = try {
                val keyFactory = KeyFactory.getInstance("RSA")
                val publicBytes = decodeKeyMaterial(rawPublic)
                val privateBytes = decodeKeyMaterial(rawPrivate)
                val pub = keyFactory.generatePublic(X509EncodedKeySpec(publicBytes)) as? RSAPublicKey
                    ?: throw IllegalStateException("Configured public key is not a valid RSAPublicKey")
                val priv = keyFactory.generatePrivate(PKCS8EncodedKeySpec(privateBytes)) as? RSAPrivateKey
                    ?: throw IllegalStateException("Configured private key is not a valid RSAPrivateKey")
                pub to priv
            } catch (ex: IllegalArgumentException) {
                throw IllegalStateException("Failed to Base64-decode configured JWT RSA keypair.", ex)
            } catch (ex: InvalidKeySpecException) {
                throw IllegalStateException(
                    "Invalid RSA key specification configured; expected X.509 public key and PKCS#8 private key.",
                    ex
                )
            }

            if (publicKey.modulus.bitLength() < MIN_RSA_KEY_BITS) {
                throw IllegalStateException(
                    "Configured RSA keypair bit length (${publicKey.modulus.bitLength()}) must be at least $MIN_RSA_KEY_BITS bits."
                )
            }
            if (publicKey.modulus != privateKey.modulus) {
                throw IllegalStateException(
                    "Configured 'authentication.jwt.public-key-base64' and 'authentication.jwt.private-key-base64' do not belong to the same RSA keypair."
                )
            }

            return KeyPair(publicKey, privateKey)
        }

        logger.warn(
            "Generating ephemeral in-memory 4096-bit RSA keypair because 'authentication.jwt.public-key-base64' and " +
                "'authentication.jwt.private-key-base64' are not configured. Issued JWTs and long-lived refresh tokens will NOT survive restarts."
        )
        val keyPairGen: KeyPairGenerator = KeyPairGenerator.getInstance("RSA")
        keyPairGen.initialize(4096)
        return keyPairGen.generateKeyPair()
    }

    private fun decodeKeyMaterial(raw: String): ByteArray {
        val sanitized = raw.replace(PEM_HEADER_FOOTER_REGEX, "").trim()
        return Base64.getMimeDecoder().decode(sanitized)
    }

    @Bean
    fun algorithm(keyPair: KeyPair): Algorithm {
        val publicKey: RSAPublicKey = keyPair.public as RSAPublicKey
        val privateKey: RSAPrivateKey = keyPair.private as RSAPrivateKey
        return Algorithm.RSA256(publicKey, privateKey)
    }

}