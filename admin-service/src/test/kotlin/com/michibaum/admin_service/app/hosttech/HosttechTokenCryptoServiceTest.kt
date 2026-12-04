package com.michibaum.admin_service.app.hosttech

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.Base64
import javax.crypto.AEADBadTagException

class HosttechTokenCryptoServiceTest {

    @Test
    fun `encrypt and decrypt round-trips token with ephemeral key and unique IVs`() {
        val service = HosttechTokenCryptoService(HosttechTokenStoreProperties())
        val userId = "user-123"
        val secretToken = "ht_live_secret_token_abc123"

        val first = service.encrypt(userId, secretToken)
        val second = service.encrypt(userId, secretToken)

        assertFalse(first.iv.contentEquals(second.iv))
        assertFalse(first.cipherText.contentEquals(second.cipherText))
        assertEquals(secretToken, service.decrypt(userId, first))
        assertEquals(secretToken, service.decrypt(userId, second))
    }

    @Test
    fun `decrypt fails with AEADBadTagException when userId AAD does not match`() {
        val service = HosttechTokenCryptoService(HosttechTokenStoreProperties())
        val encrypted = service.encrypt("user-alice", "alice-token")

        assertThrows(AEADBadTagException::class.java) {
            service.decrypt("user-bob", encrypted)
        }
    }

    @Test
    fun `decrypt fails when ciphertext is tampered`() {
        val service = HosttechTokenCryptoService(HosttechTokenStoreProperties())
        val encrypted = service.encrypt("user-alice", "alice-token")
        val tamperedBytes = encrypted.cipherText.also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        val tampered = EncryptedHosttechToken(cipherText = tamperedBytes, iv = encrypted.iv)

        assertThrows(AEADBadTagException::class.java) {
            service.decrypt("user-alice", tampered)
        }
    }

    @Test
    fun `configured Base64 256-bit key decrypts across service instances and rejects invalid key size`() {
        val rawKey = ByteArray(32) { index -> (index + 1).toByte() }
        val base64Key = Base64.getEncoder().encodeToString(rawKey)
        val props = HosttechTokenStoreProperties(encryptionKeyBase64 = base64Key)

        val firstInstance = HosttechTokenCryptoService(props)
        val secondInstance = HosttechTokenCryptoService(props)

        val encrypted = firstInstance.encrypt("user-42", "cross-instance-token")
        assertEquals("cross-instance-token", secondInstance.decrypt("user-42", encrypted))

        val shortKey = Base64.getEncoder().encodeToString(ByteArray(16))
        assertThrows(IllegalArgumentException::class.java) {
            HosttechTokenCryptoService(HosttechTokenStoreProperties(encryptionKeyBase64 = shortKey))
        }
    }

    @Test
    fun `toString redacts sensitive values`() {
        val rawKey = Base64.getEncoder().encodeToString(ByteArray(32) { 7 })
        val props = HosttechTokenStoreProperties(encryptionKeyBase64 = rawKey)
        val service = HosttechTokenCryptoService(props)
        val encrypted = service.encrypt("user-1", "my-super-secret-token")

        assertFalse(encrypted.toString().contains("my-super-secret-token"))
        assertEquals("EncryptedHosttechToken([REDACTED])", encrypted.toString())
        assertFalse(props.toString().contains(rawKey))
        assertNotEquals(rawKey, props.toString())
    }
}
