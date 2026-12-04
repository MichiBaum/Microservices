package com.michibaum.admin_service.app.hosttech

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.Ticker
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Component
import java.security.GeneralSecurityException

@Component
class HosttechTokenStore internal constructor(
    properties: HosttechTokenStoreProperties,
    private val cryptoService: HosttechTokenCryptoService,
    ticker: Ticker
) {
    @Autowired
    constructor(
        properties: HosttechTokenStoreProperties,
        cryptoService: HosttechTokenCryptoService
    ) : this(properties, cryptoService, Ticker.systemTicker())

    private val cache: Cache<String, EncryptedHosttechToken> = Caffeine.newBuilder()
        .maximumSize(properties.maxUsers)
        .expireAfterAccess(properties.ttl)
        .ticker(ticker)
        .build()

    fun validateFormat(rawToken: String): String {
        val trimmed = rawToken.trim()
        if (trimmed.isEmpty()) {
            throw InvalidHosttechTokenException("Hosttech API token must not be blank.")
        }
        if (trimmed.any { it.code <= 0x20 || it.code >= 0x7F }) {
            throw InvalidHosttechTokenException("Hosttech API token contains invalid characters.")
        }
        return trimmed
    }

    fun save(userId: String, plainToken: String) {
        val normalized = validateFormat(plainToken)
        val encrypted = cryptoService.encrypt(userId, normalized)
        cache.put(userId, encrypted)
    }

    fun getDecryptedToken(userId: String): String? {
        val encrypted = cache.getIfPresent(userId) ?: return null
        return try {
            cryptoService.decrypt(userId, encrypted)
        } catch (_: GeneralSecurityException) {
            cache.invalidate(userId)
            null
        }
    }

    fun requireDecryptedToken(userId: String): String =
        getDecryptedToken(userId) ?: throw MissingHosttechTokenException()

    fun isConfigured(userId: String): Boolean =
        cache.getIfPresent(userId) != null

    fun remove(userId: String) {
        cache.invalidate(userId)
    }
}
