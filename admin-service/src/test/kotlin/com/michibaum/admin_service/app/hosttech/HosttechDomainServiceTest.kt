package com.michibaum.admin_service.app.hosttech

import com.michibaum.admin_service.app.hosttech.client.HosttechClient
import com.michibaum.admin_service.app.hosttech.client.HosttechClientProperties
import com.michibaum.admin_service.app.hosttech.client.HosttechRecord
import com.michibaum.admin_service.app.hosttech.client.HosttechZone
import com.sun.net.httpserver.HttpServer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.web.client.RestClient
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class HosttechDomainServiceTest {

    private val hosttechClient = mockk<HosttechClient>().also {
        every { it.properties } returns HosttechClientProperties()
    }
    private val storeProps = HosttechTokenStoreProperties()
    private val tokenStore = HosttechTokenStore(storeProps, HosttechTokenCryptoService(storeProps))

    private val service = HosttechDomainService(hosttechClient, tokenStore)

    @Test
    fun `verifyAndSaveToken verifies token via HosttechClient and stores encrypted token on success`() {
        every { hosttechClient.verifyToken("valid-hosttech-token") } returns Unit

        service.verifyAndSaveToken("user-1", "  valid-hosttech-token  ")

        verify(exactly = 1) { hosttechClient.verifyToken("valid-hosttech-token") }
        assertTrue(tokenStore.isConfigured("user-1"))
        assertEquals("valid-hosttech-token", tokenStore.requireDecryptedToken("user-1"))
    }

    @Test
    fun `verifyAndSaveToken throws InvalidHosttechTokenException on 401 without storing token`() {
        every {
            hosttechClient.verifyToken("rejected-token")
        } throws InvalidHosttechTokenException("Hosttech rejected the provided API token.")

        val ex = assertThrows(InvalidHosttechTokenException::class.java) {
            service.verifyAndSaveToken("user-401", "rejected-token")
        }

        assertFalse(ex.message.orEmpty().contains("rejected-token"))
        assertFalse(tokenStore.isConfigured("user-401"))
    }

    @Test
    fun `verifyAndSaveToken throws UpstreamHosttechException on 503 without storing token`() {
        every {
            hosttechClient.verifyToken("valid-but-upstream-down")
        } throws UpstreamHosttechException("Failed to verify token with Hosttech API (status 503).", 503)

        val ex = assertThrows(UpstreamHosttechException::class.java) {
            service.verifyAndSaveToken("user-503", "valid-but-upstream-down")
        }

        assertFalse(ex.message.orEmpty().contains("valid-but-upstream-down"))
        assertFalse(tokenStore.isConfigured("user-503"))
    }

    @Test
    fun `getAllZonesForUser throws MissingHosttechTokenException when unconfigured and evicts revoked token on 401`() {
        assertThrows(MissingHosttechTokenException::class.java) {
            service.getAllZonesForUser("unconfigured-user")
        }

        tokenStore.save("revoked-user", "revoked-token")
        every {
            hosttechClient.getZonesPage("revoked-token", 100, 0)
        } throws InvalidHosttechTokenException("Stored Hosttech API token was rejected or revoked by Hosttech.")

        assertThrows(InvalidHosttechTokenException::class.java) {
            service.getAllZonesForUser("revoked-user")
        }
        assertFalse(tokenStore.isConfigured("revoked-user"))
    }

    @Test
    fun `getAllZones paginates when 100 zones returned`() {
        val token = "test-token"
        val firstPage = (1..100).map { HosttechZone(id = it, name = "zone-$it.ch") }
        val secondPage = listOf(HosttechZone(id = 101, name = "zone-101.ch"))

        every { hosttechClient.getZonesPage(token, 100, 0) } returns firstPage
        every { hosttechClient.getZonesPage(token, 100, 100) } returns secondPage

        val result = service.getAllZones(token)

        assertEquals(101, result.size)
        verify(exactly = 1) { hosttechClient.getZonesPage(token, 100, 0) }
        verify(exactly = 1) { hosttechClient.getZonesPage(token, 100, 100) }
    }

    @Test
    fun `removeAllAcmeChallengeRecords removes subdomain _acme-challenge records case-insensitively and handles 404 idempotently`() {
        val token = "test-token"
        val zoneId = 123
        val zone = HosttechZone(id = zoneId, name = "michibaum.ch")

        val rootAcme = HosttechRecord.TXT(id = 1, name = "_acme-challenge", text = "tok1")
        val subAcme = HosttechRecord.TXT(id = 2, name = "_acme-challenge.admin", text = "tok2")
        val alreadyDeletedAcme = HosttechRecord.TXT(id = 3, name = "_ACME-CHALLENGE.api.dev", text = "tok3")
        val nonMatchingDash = HosttechRecord.TXT(id = 4, name = "_acme-challenge-other", text = "other")
        val nullIdAcme = HosttechRecord.TXT(id = null, name = "_acme-challenge.nullid", text = "nullid")

        every { hosttechClient.getZonesPage(token, 100, 0) } returns listOf(zone)
        every {
            hosttechClient.getZoneRecords(token, zoneId.toString(), "TXT")
        } returns listOf(rootAcme, subAcme, alreadyDeletedAcme, nonMatchingDash, nullIdAcme)
        every { hosttechClient.deleteZoneRecord(token, zoneId.toString(), 1) } returns true
        every { hosttechClient.deleteZoneRecord(token, zoneId.toString(), 2) } returns true
        every { hosttechClient.deleteZoneRecord(token, zoneId.toString(), 3) } returns false

        val result = service.removeAllAcmeChallengeRecords(token)

        assertEquals(1, result.scannedZones)
        assertEquals(2, result.deletedRecords)
        assertTrue(result.failedZones.isEmpty())

        verify(exactly = 1) { hosttechClient.deleteZoneRecord(token, zoneId.toString(), 1) }
        verify(exactly = 1) { hosttechClient.deleteZoneRecord(token, zoneId.toString(), 2) }
        verify(exactly = 1) { hosttechClient.deleteZoneRecord(token, zoneId.toString(), 3) }
        verify(exactly = 0) { hosttechClient.deleteZoneRecord(token, zoneId.toString(), 4) }
    }

    @Test
    fun `removeAllAcmeChallengeRecords isolates partial zone failures and completes remaining zones`() {
        val token = "test-token"
        val zones = listOf(
            HosttechZone(id = 1, name = "alpha.ch"),
            HosttechZone(id = 2, name = "rate-limited.ch"),
            HosttechZone(id = 3, name = "gamma.ch")
        )

        every { hosttechClient.getZonesPage(token, 100, 0) } returns zones
        every {
            hosttechClient.getZoneRecords(token, "1", "TXT")
        } returns listOf(HosttechRecord.TXT(id = 10, name = "_acme-challenge", text = "a"))
        every {
            hosttechClient.getZoneRecords(token, "2", "TXT")
        } throws UpstreamHosttechException("Hosttech API request failed (status 429).", 429)
        every {
            hosttechClient.getZoneRecords(token, "3", "TXT")
        } returns listOf(HosttechRecord.TXT(id = 30, name = "_acme-challenge.sub", text = "g"))

        every { hosttechClient.deleteZoneRecord(token, "1", 10) } returns true
        every { hosttechClient.deleteZoneRecord(token, "3", 30) } returns true

        val result = service.removeAllAcmeChallengeRecords(token)

        assertEquals(3, result.scannedZones)
        assertEquals(2, result.deletedRecords)
        assertEquals(listOf("rate-limited.ch"), result.failedZones)
    }

    @Test
    fun `removeAllAcmeChallengeRecords respects maxConcurrency semaphore bound across virtual threads`() {
        val maxConcurrency = 3
        val boundedClient = mockk<HosttechClient>()
        every { boundedClient.properties } returns HosttechClientProperties(maxConcurrency = maxConcurrency)

        val boundedService = HosttechDomainService(boundedClient, tokenStore)
        val zones = (1..12).map { HosttechZone(id = it, name = "zone-$it.ch") }
        every { boundedClient.getZonesPage("tok", 100, 0) } returns zones

        val active = AtomicInteger(0)
        val peak = AtomicInteger(0)

        every { boundedClient.getZoneRecords("tok", any(), "TXT") } answers {
            val current = active.incrementAndGet()
            peak.accumulateAndGet(current, ::maxOf)
            try {
                Thread.sleep(25)
                emptyList()
            } finally {
                active.decrementAndGet()
            }
        }

        val result = boundedService.removeAllAcmeChallengeRecords("tok")

        assertEquals(12, result.scannedZones)
        assertEquals(0, result.deletedRecords)
        assertTrue(result.failedZones.isEmpty())
        assertTrue(peak.get() in 2..maxConcurrency, "Expected peak concurrency in 2..$maxConcurrency, got ${peak.get()}")
    }

    @Test
    fun `verifyAndSaveToken and removeAllAcmeChallengeRecordsForUser work end-to-end over real HTTP`() {
        val deletedPaths = Collections.synchronizedList(mutableListOf<String>())
        val capturedAuthHeaders = Collections.synchronizedList(mutableListOf<String?>())

        val server = HttpServer.create(InetSocketAddress(0), 0)
        try {
            server.createContext("/api/user/v1/me") { exchange ->
                val authHeader = exchange.requestHeaders.getFirst("Authorization")
                capturedAuthHeaders.add(authHeader)
                if (authHeader == "Bearer live-test-token") {
                    val body = """{"data":{"id":7,"name":"Michi"}}""".toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                } else {
                    val body = """{"message":"Unauthenticated."}""".toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(401, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
            }
            server.createContext("/api/user/v1/zones") { exchange ->
                capturedAuthHeaders.add(exchange.requestHeaders.getFirst("Authorization"))
                val path = exchange.requestURI.path
                when {
                    exchange.requestMethod == "GET" && path == "/api/user/v1/zones" -> {
                        val body = """{"data":[{"id":42,"name":"michibaum.ch"}]}""".toByteArray()
                        exchange.responseHeaders.add("Content-Type", "application/json")
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.use { it.write(body) }
                    }
                    exchange.requestMethod == "GET" && path == "/api/user/v1/zones/42/records" -> {
                        val body = """
                            {
                              "data": [
                                {"id": 10, "type": "TXT", "name": "_acme-challenge", "text": "tok1", "ttl": 600},
                                {"id": 11, "type": "TXT", "name": "_acme-challenge.admin", "text": "tok2", "ttl": 600},
                                {"id": 12, "type": "TXT", "name": "", "text": "v=spf1 -all", "ttl": 3600}
                              ]
                            }
                        """.trimIndent().toByteArray()
                        exchange.responseHeaders.add("Content-Type", "application/json")
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.use { it.write(body) }
                    }
                    exchange.requestMethod == "DELETE" -> {
                        deletedPaths.add(path)
                        exchange.sendResponseHeaders(204, -1)
                        exchange.close()
                    }
                    else -> {
                        exchange.sendResponseHeaders(404, -1)
                        exchange.close()
                    }
                }
            }
            server.start()

            val liveClient = HosttechClient(
                RestClient.builder(),
                HosttechClientProperties(baseUri = "http://localhost:${server.address.port}")
            )
            val liveStoreProps = HosttechTokenStoreProperties()
            val liveTokenStore = HosttechTokenStore(liveStoreProps, HosttechTokenCryptoService(liveStoreProps))
            val realService = HosttechDomainService(liveClient, liveTokenStore)

            assertThrows(InvalidHosttechTokenException::class.java) {
                realService.verifyAndSaveToken("user-live", "wrong-token")
            }
            assertFalse(liveTokenStore.isConfigured("user-live"))

            realService.verifyAndSaveToken("user-live", "live-test-token")
            assertTrue(liveTokenStore.isConfigured("user-live"))

            val cleanupResult = realService.removeAllAcmeChallengeRecordsForUser("user-live")

            assertEquals(1, cleanupResult.scannedZones)
            assertEquals(2, cleanupResult.deletedRecords)
            assertTrue(cleanupResult.failedZones.isEmpty())
            assertEquals(
                listOf(
                    "/api/user/v1/zones/42/records/10",
                    "/api/user/v1/zones/42/records/11"
                ),
                deletedPaths
            )
            assertEquals("Bearer wrong-token", capturedAuthHeaders.first())
            assertTrue(capturedAuthHeaders.drop(1).all { it == "Bearer live-test-token" })
        } finally {
            server.stop(0)
        }
    }
}
