package com.michibaum.admin_service.app.hosttech

import org.springframework.stereotype.Component
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class EncryptedHosttechToken(
    cipherText: ByteArray,
    iv: ByteArray
) {
    private val cipherTextBytes: ByteArray = cipherText.copyOf()
    private val ivBytes: ByteArray = iv.copyOf()

    val cipherText: ByteArray
        get() = cipherTextBytes.copyOf()

    val iv: ByteArray
        get() = ivBytes.copyOf()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedHosttechToken) return false
        return cipherTextBytes.contentEquals(other.cipherTextBytes) && ivBytes.contentEquals(other.ivBytes)
    }

    override fun hashCode(): Int {
        var result = cipherTextBytes.contentHashCode()
        result = 31 * result + ivBytes.contentHashCode()
        return result
    }

    override fun toString(): String = "EncryptedHosttechToken([REDACTED])"
}

@Component
class HosttechTokenCryptoService(
    properties: HosttechTokenStoreProperties
) {
    companion object {
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_ALGORITHM = "AES"
        private const val AES_KEY_BITS = 256
        private const val AES_KEY_BYTES = AES_KEY_BITS / 8
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }

    private val secureRandom = SecureRandom()
    private val secretKey: SecretKey = resolveSecretKey(properties.encryptionKeyBase64)

    fun encrypt(userId: String, plainToken: String): EncryptedHosttechToken {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(userId.toByteArray(Charsets.UTF_8))

        val plainBytes = plainToken.toByteArray(Charsets.UTF_8)
        try {
            val cipherText = cipher.doFinal(plainBytes)
            return EncryptedHosttechToken(cipherText = cipherText, iv = iv)
        } finally {
            plainBytes.fill(0)
        }
    }

    fun decrypt(userId: String, encrypted: EncryptedHosttechToken): String {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, encrypted.iv))
        cipher.updateAAD(userId.toByteArray(Charsets.UTF_8))

        val decryptedBytes = cipher.doFinal(encrypted.cipherText)
        try {
            return String(decryptedBytes, Charsets.UTF_8)
        } finally {
            decryptedBytes.fill(0)
        }
    }

    private fun resolveSecretKey(encryptionKeyBase64: String?): SecretKey {
        if (encryptionKeyBase64.isNullOrBlank()) {
            val generator = KeyGenerator.getInstance(KEY_ALGORITHM)
            generator.init(AES_KEY_BITS, secureRandom)
            return generator.generateKey()
        }

        val decoded = Base64.getDecoder().decode(encryptionKeyBase64.trim())
        require(decoded.size == AES_KEY_BYTES) {
            "hosttech.token-store.encryption-key-base64 must decode to exactly $AES_KEY_BYTES bytes (256-bit AES key)"
        }
        try {
            return SecretKeySpec(decoded, KEY_ALGORITHM)
        } finally {
            decoded.fill(0)
        }
    }
}
