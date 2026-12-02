package com.michibaum.admin_service.app.domain

import com.michibaum.admin_service.app.domain.api.*
import com.michibaum.admin_service.app.domain.model.*
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HosttechDomainServiceTest {

    private val zonesApi = mockk<ZonesApi>()
    private val recordsApi = mockk<RecordsApi>()
    private val tokensApi = mockk<TokensApi>()
    private val toolsApi = mockk<ToolsApi>()
    private val usersApi = mockk<UsersApi>()
    private val nameserversetsApi = mockk<NameserversetsApi>()
    private val storeProps = HosttechTokenStoreProperties()
    private val tokenStore = HosttechTokenStore(storeProps, HosttechTokenCryptoService(storeProps))

    private val service = HosttechDomainService(
        zonesApi, recordsApi, tokensApi, toolsApi, usersApi, nameserversetsApi, tokenStore
    )

    @Test
    fun `verifyAndSaveToken verifies token via apiUserV1MeGet and stores encrypted token on success`() {
        var capturedToken: String? = null
        every { usersApi.apiUserV1MeGet() } answers {
            capturedToken = HosttechAuthContext.getToken()
            ApiUserV1MeGet200Response()
        }

        service.verifyAndSaveToken("user-1", "  valid-hosttech-token  ")

        assertEquals("valid-hosttech-token", capturedToken)
        assertTrue(tokenStore.isConfigured("user-1"))
        assertEquals("valid-hosttech-token", tokenStore.requireDecryptedToken("user-1"))
    }

    @Test
    fun `verifyAndSaveToken throws InvalidHosttechTokenException on 401 without storing token`() {
        every { usersApi.apiUserV1MeGet() } throws ApiException(401, "Unauthenticated")

        val ex = assertThrows(InvalidHosttechTokenException::class.java) {
            service.verifyAndSaveToken("user-401", "rejected-token")
        }

        assertFalse(ex.message.orEmpty().contains("rejected-token"))
        assertFalse(tokenStore.isConfigured("user-401"))
    }

    @Test
    fun `verifyAndSaveToken throws UpstreamHosttechException on 500 without storing token`() {
        every { usersApi.apiUserV1MeGet() } throws ApiException(503, "Service Unavailable")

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
        every { zonesApi.apiUserV1ZonesGet("*", 100, 0) } throws ApiException(401, "Unauthenticated")

        assertThrows(InvalidHosttechTokenException::class.java) {
            service.getAllZonesForUser("revoked-user")
        }
        assertFalse(tokenStore.isConfigured("revoked-user"))
    }

    @Test
    fun `getAllZones calls zonesApi and paginates when 100 zones returned`() {
        val token = "test-token"
        val firstPage = (1..100).map { ZoneWithoutRecords(it) }
        val secondPage = listOf(ZoneWithoutRecords(101))

        every { zonesApi.apiUserV1ZonesGet("*", 100, 0) } returns ApiUserV1ZonesGet200Response().apply {
            setData(firstPage)
        }
        every { zonesApi.apiUserV1ZonesGet("*", 100, 100) } returns ApiUserV1ZonesGet200Response().apply {
            setData(secondPage)
        }

        val result = service.getAllZones(token)

        assertEquals(101, result.size)
        verify(exactly = 1) { zonesApi.apiUserV1ZonesGet("*", 100, 0) }
        verify(exactly = 1) { zonesApi.apiUserV1ZonesGet("*", 100, 100) }
    }

    @Test
    fun `removeAllAcmeChallengeRecords removes TXT records with _acme-challenge name`() {
        val token = "test-token"
        val zoneId = 123
        val recordId = 456

        val zone = ZoneWithoutRecords(zoneId)
        val zonesResponse = ApiUserV1ZonesGet200Response().apply {
            setData(listOf(zone))
        }

        val txtRecord = TXTRecord(recordId, "TXT").apply {
            setName("_acme-challenge")
        }
        val record = Record(txtRecord)

        val recordsResponse = ApiUserV1ZonesZoneIdRecordsGet200Response().apply {
            setData(listOf(record))
        }

        every { zonesApi.apiUserV1ZonesGet("*", 100, 0) } returns zonesResponse
        every { recordsApi.apiUserV1ZonesZoneIdRecordsGet(zoneId.toString(), "TXT") } returns recordsResponse
        every { recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(zoneId.toString(), recordId) } returns Unit

        service.removeAllAcmeChallengeRecords(token)

        verify(exactly = 1) {
            recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(zoneId.toString(), recordId)
        }
    }

    @Test
    fun `removeAllAcmeChallengeRecords ignores non _acme-challenge records`() {
        val token = "test-token"
        val zoneId = 123

        val zone = ZoneWithoutRecords(zoneId)
        val zonesResponse = ApiUserV1ZonesGet200Response().apply {
            setData(listOf(zone))
        }

        val txtRecord = TXTRecord(456, "TXT").apply {
            setName("other")
        }
        val record = Record(txtRecord)

        val recordsResponse = ApiUserV1ZonesZoneIdRecordsGet200Response().apply {
            setData(listOf(record))
        }

        every { zonesApi.apiUserV1ZonesGet("*", 100, 0) } returns zonesResponse
        every { recordsApi.apiUserV1ZonesZoneIdRecordsGet(zoneId.toString(), "TXT") } returns recordsResponse

        service.removeAllAcmeChallengeRecords(token)

        verify(exactly = 0) {
            recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(any(), any())
        }
    }

    @Test
    fun `removeAllAcmeChallengeRecords removes subdomain _acme-challenge records case-insensitively and ignores unrelated prefixes`() {
        val token = "test-token"
        val zoneId = 123

        val zone = ZoneWithoutRecords(zoneId)
        val zonesResponse = ApiUserV1ZonesGet200Response().apply {
            setData(listOf(zone))
        }

        val rootAcme = Record(TXTRecord(1, "TXT").apply { setName("_acme-challenge") })
        val subAcme = Record(TXTRecord(2, "TXT").apply { setName("_acme-challenge.admin") })
        val deepSubAcmeUpper = Record(TXTRecord(3, "TXT").apply { setName("_ACME-CHALLENGE.api.dev") })
        val nonMatchingDash = Record(TXTRecord(4, "TXT").apply { setName("_acme-challenge-other") })
        val nullIdAcme = Record(TXTRecord(null, "TXT").apply { setName("_acme-challenge.nullid") })

        val recordsResponse = ApiUserV1ZonesZoneIdRecordsGet200Response().apply {
            setData(listOf(rootAcme, subAcme, deepSubAcmeUpper, nonMatchingDash, nullIdAcme))
        }

        every { zonesApi.apiUserV1ZonesGet("*", 100, 0) } returns zonesResponse
        every { recordsApi.apiUserV1ZonesZoneIdRecordsGet(zoneId.toString(), "TXT") } returns recordsResponse
        every { recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(zoneId.toString(), any()) } returns Unit

        service.removeAllAcmeChallengeRecords(token)

        verify(exactly = 1) { recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(zoneId.toString(), 1) }
        verify(exactly = 1) { recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(zoneId.toString(), 2) }
        verify(exactly = 1) { recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(zoneId.toString(), 3) }
        verify(exactly = 0) { recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(zoneId.toString(), 4) }
    }

    @Test
    fun `verifyAndSaveToken and removeAllAcmeChallengeRecordsForUser work end-to-end over real HTTP`() {
        val deletedPaths = mutableListOf<String>()
        val capturedAuthHeaders = mutableListOf<String?>()

        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(0), 0)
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

            val config = HosttechConfiguration()
            val apiClient = config.hosttechApiClient("http://localhost:${server.address.port}")
            val liveStoreProps = HosttechTokenStoreProperties()
            val liveTokenStore = HosttechTokenStore(liveStoreProps, HosttechTokenCryptoService(liveStoreProps))
            val realService = HosttechDomainService(
                config.zonesApi(apiClient),
                config.recordsApi(apiClient),
                config.tokensApi(apiClient),
                config.toolsApi(apiClient),
                config.usersApi(apiClient),
                config.nameserversetsApi(apiClient),
                liveTokenStore
            )

            assertThrows(InvalidHosttechTokenException::class.java) {
                realService.verifyAndSaveToken("user-live", "wrong-token")
            }
            assertFalse(liveTokenStore.isConfigured("user-live"))

            realService.verifyAndSaveToken("user-live", "live-test-token")
            assertTrue(liveTokenStore.isConfigured("user-live"))

            realService.removeAllAcmeChallengeRecordsForUser("user-live")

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
