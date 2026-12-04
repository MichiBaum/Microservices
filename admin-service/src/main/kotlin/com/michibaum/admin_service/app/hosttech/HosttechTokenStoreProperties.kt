package com.michibaum.admin_service.app.hosttech

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "hosttech.token-store")
data class HosttechTokenStoreProperties(
    val ttl: Duration = Duration.ofHours(8),
    val maxUsers: Long = 100,
    val encryptionKeyBase64: String? = null
) {
    override fun toString(): String =
        "HosttechTokenStoreProperties(ttl=$ttl, maxUsers=$maxUsers, encryptionKeyConfigured=${!encryptionKeyBase64.isNullOrBlank()})"
}
