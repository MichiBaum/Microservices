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

    @Test
    fun `loads PEM-wrapped multi-line RSA keypair`() {
        val generated = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val mimeEncoder = Base64.getMimeEncoder(64, "\n".toByteArray())
        val pemPublic = "-----BEGIN PUBLIC KEY-----\n${mimeEncoder.encodeToString(generated.public.encoded)}\n-----END PUBLIC KEY-----"
        val pemPrivate = "-----BEGIN PRIVATE KEY-----\n${mimeEncoder.encodeToString(generated.private.encoded)}\n-----END PRIVATE KEY-----"

        val loaded = keysGenerator.keyPair(AuthenticationJwtProperties(publicKeyBase64 = pemPublic, privateKeyBase64 = pemPrivate))

        assertArrayEquals(generated.public.encoded, loaded.public.encoded)
        assertArrayEquals(generated.private.encoded, loaded.private.encoded)
    }

    @Test
    fun `throws IllegalStateException when configured key material is not valid X509 or PKCS8 DER`() {
        val props = AuthenticationJwtProperties(publicKeyBase64 = "not-a-valid-der-key", privateKeyBase64 = "not-a-valid-der-key")
        assertThrows(IllegalStateException::class.java) {
            keysGenerator.keyPair(props)
        }
    }

    @Test
    fun `throws IllegalStateException when public and private keys belong to different keypairs`() {
        val kp1 = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val kp2 = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val props = AuthenticationJwtProperties(
            publicKeyBase64 = Base64.getEncoder().encodeToString(kp1.public.encoded),
            privateKeyBase64 = Base64.getEncoder().encodeToString(kp2.private.encoded)
        )

        assertThrows(IllegalStateException::class.java) {
            keysGenerator.keyPair(props)
        }
    }

    @Test
    fun `loads valid 4096-bit RSA keypair from application-dev yml`() {
        val sources = org.springframework.boot.env.YamlPropertySourceLoader()
            .load("application-dev", org.springframework.core.io.ClassPathResource("application-dev.yml"))
        val env = org.springframework.core.env.StandardEnvironment().apply {
            sources.forEach { propertySources.addFirst(it) }
        }
        val props = org.springframework.boot.context.properties.bind.Binder.get(env)
            .bind("authentication.jwt", AuthenticationJwtProperties::class.java)
            .get()

        val loaded = keysGenerator.keyPair(props)
        val rsaPub = loaded.public as java.security.interfaces.RSAPublicKey
        org.junit.jupiter.api.Assertions.assertEquals(4096, rsaPub.modulus.bitLength())
    }
}
