package com.michibaum.admin_service.app.hosttech.client

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "hosttech.api")
data class HosttechClientProperties(
    val baseUri: String = DEFAULT_BASE_URI,
    val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
    val readTimeout: Duration = DEFAULT_READ_TIMEOUT,
    val maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY
) {
    init {
        require(baseUri.isNotBlank()) { "hosttech.api.base-uri must not be blank" }
        require(!connectTimeout.isNegative && !connectTimeout.isZero) {
            "hosttech.api.connect-timeout must be positive"
        }
        require(!readTimeout.isNegative && !readTimeout.isZero) {
            "hosttech.api.read-timeout must be positive"
        }
        require(maxConcurrency >= 1) { "hosttech.api.max-concurrency must be at least 1" }
    }

    companion object {
        const val DEFAULT_BASE_URI: String = "https://api.ns1.hosttech.eu"
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(5)
        val DEFAULT_READ_TIMEOUT: Duration = Duration.ofSeconds(10)
        const val DEFAULT_MAX_CONCURRENCY: Int = 5
    }
}
