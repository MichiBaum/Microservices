package com.michibaum.authentication_service.app.authentication

import com.auth0.jwt.algorithms.Algorithm
import com.michibaum.authentication_service.config.AuthenticationJwtProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

@Configuration
@EnableConfigurationProperties(AuthenticationJwtProperties::class)
class KeysGenerator {

    @Bean
    fun keyPair(jwtProperties: AuthenticationJwtProperties = AuthenticationJwtProperties()): KeyPair {
        if (jwtProperties.publicKeyBase64.isNotBlank() && jwtProperties.privateKeyBase64.isNotBlank()) {
            val keyFactory = KeyFactory.getInstance("RSA")
            val publicBytes = Base64.getDecoder().decode(jwtProperties.publicKeyBase64.trim())
            val privateBytes = Base64.getDecoder().decode(jwtProperties.privateKeyBase64.trim())
            val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(publicBytes))
            val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(privateBytes))
            return KeyPair(publicKey, privateKey)
        }

        val keyPairGen: KeyPairGenerator = KeyPairGenerator.getInstance("RSA")
        keyPairGen.initialize(4096)
        return keyPairGen.generateKeyPair()
    }

    @Bean
    fun algorithm(keyPair: KeyPair): Algorithm {
        val publicKey: RSAPublicKey = keyPair.public as RSAPublicKey
        val privateKey: RSAPrivateKey = keyPair.private as RSAPrivateKey
        return Algorithm.RSA256(publicKey, privateKey)
    }

}