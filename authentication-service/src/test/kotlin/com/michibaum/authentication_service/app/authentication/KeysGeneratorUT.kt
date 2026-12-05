package com.michibaum.authentication_service.app.authentication

import com.michibaum.authentication_service.config.AuthenticationJwtProperties
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.util.Base64

class KeysGeneratorUT {

    private val keysGenerator = KeysGenerator()

    @Test
    fun `throws IllegalStateException when only publicKeyBase64 is configured`() {
        val props = AuthenticationJwtProperties(publicKeyBase64 = "cHVibGlj", privateKeyBase64 = "")
        assertThrows(IllegalStateException::class.java) {
            keysGenerator.keyPair(props)
        }
    }

    @Test
    fun `throws IllegalStateException when only privateKeyBase64 is configured`() {
        val props = AuthenticationJwtProperties(publicKeyBase64 = "", privateKeyBase64 = "cHJpdmF0ZQ==")
        assertThrows(IllegalStateException::class.java) {
            keysGenerator.keyPair(props)
        }
    }

    @Test
    fun `loads configured RSA keypair when both public and private keys are provided`() {
        val generated = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val props = AuthenticationJwtProperties(
            publicKeyBase64 = Base64.getEncoder().encodeToString(generated.public.encoded),
            privateKeyBase64 = Base64.getEncoder().encodeToString(generated.private.encoded)
        )

        val loaded = keysGenerator.keyPair(props)

        assertArrayEquals(generated.public.encoded, loaded.public.encoded)
        assertArrayEquals(generated.private.encoded, loaded.private.encoded)
    }
}
