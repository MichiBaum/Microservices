package com.michibaum.admin_service.app.hosttech

import com.github.benmanes.caffeine.cache.Ticker
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.util.concurrent.atomic.AtomicLong

class HosttechTokenStoreTest {

    private class FakeTicker : Ticker {
        private val nanos = AtomicLong(0L)
        override fun read(): Long = nanos.get()
        fun advance(duration: Duration) {
            nanos.addAndGet(duration.toNanos())
        }
    }

    @Test
    fun `save get isConfigured and remove manage per-user tokens independently`() {
        val props = HosttechTokenStoreProperties(ttl = Duration.ofMinutes(30), maxUsers = 10)
        val store = HosttechTokenStore(props, HosttechTokenCryptoService(props), FakeTicker())

        assertFalse(store.isConfigured("user-1"))
        assertNull(store.getDecryptedToken("user-1"))
        assertThrows(MissingHosttechTokenException::class.java) {
            store.requireDecryptedToken("user-1")
        }

        store.save("user-1", "  token-one  ")
        store.save("user-2", "token-two")

        assertTrue(store.isConfigured("user-1"))
        assertTrue(store.isConfigured("user-2"))
        assertEquals("token-one", store.requireDecryptedToken("user-1"))
        assertEquals("token-two", store.requireDecryptedToken("user-2"))

        store.remove("user-1")
        assertFalse(store.isConfigured("user-1"))
        assertTrue(store.isConfigured("user-2"))
    }

    @Test
    fun `tokens expire after idle TTL and slide on access`() {
        val ticker = FakeTicker()
        val props = HosttechTokenStoreProperties(ttl = Duration.ofMinutes(10), maxUsers = 10)
        val store = HosttechTokenStore(props, HosttechTokenCryptoService(props), ticker)

        store.save("user-1", "sliding-token")

        ticker.advance(Duration.ofMinutes(6))
        assertEquals("sliding-token", store.getDecryptedToken("user-1"))

        ticker.advance(Duration.ofMinutes(6))
        assertEquals("sliding-token", store.getDecryptedToken("user-1"))

        ticker.advance(Duration.ofMinutes(11))
        assertNull(store.getDecryptedToken("user-1"))
        assertFalse(store.isConfigured("user-1"))
    }

    @Test
    fun `validateFormat rejects blank whitespace and control characters`() {
        val props = HosttechTokenStoreProperties()
        val store = HosttechTokenStore(props, HosttechTokenCryptoService(props))

        assertThrows(InvalidHosttechTokenException::class.java) {
            store.validateFormat("   ")
        }
        assertThrows(InvalidHosttechTokenException::class.java) {
            store.validateFormat("bad\ntoken")
        }
        assertThrows(InvalidHosttechTokenException::class.java) {
            store.validateFormat("token with space")
        }
    }
}
