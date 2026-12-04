package com.michibaum.admin_service.app.hosttech

import com.michibaum.admin_service.app.hosttech.client.HosttechClient
import com.michibaum.admin_service.app.hosttech.client.HosttechClientProperties
import com.michibaum.admin_service.app.hosttech.client.HosttechRecord
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.web.client.RestClient
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.Executors

class HosttechConfigurationTest {

    private val configuration = HosttechConfiguration()

    private fun emptyBuilderProvider(): ObjectProvider<RestClient.Builder> = object : ObjectProvider<RestClient.Builder> {
        override fun getObject(vararg args: Any?): RestClient.Builder = RestClient.builder()
        override fun getIfAvailable(): RestClient.Builder? = null
        override fun getIfUnique(): RestClient.Builder? = null
        override fun getObject(): RestClient.Builder = RestClient.builder()
    }

    @Test
    fun `HosttechClientProperties exposes sensible defaults and validates constraints`() {
        val defaults = HosttechClientProperties()
        assertEquals("https://api.ns1.hosttech.eu", defaults.baseUri)
        assertEquals(Duration.ofSeconds(5), defaults.connectTimeout)
        assertEquals(Duration.ofSeconds(10), defaults.readTimeout)
        assertEquals(5, defaults.maxConcurrency)

        assertThrows(IllegalArgumentException::class.java) {
            HosttechClientProperties(baseUri = "   ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            HosttechClientProperties(connectTimeout = Duration.ZERO)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HosttechClientProperties(readTimeout = Duration.ofMillis(-1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            HosttechClientProperties(maxConcurrency = 0)
        }
    }

    @Test
    fun `hosttechClient bean wires properties and deserializes all 10 DNS record types plus unknown fallback`() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        try {
            server.createContext("/api/user/v1/zones/99/records") { exchange ->
                val json = """
                    {
                      "data": [
                        {"id": 101, "type": "TXT", "name": "_acme-challenge", "text": "challenge-token-1", "ttl": 600, "comment": "ACME root", "unexpected_future_field": "ignored"},
                        {"id": 102, "type": "TLSA", "name": "_443._tcp", "text": "0 0 1 d2abde24", "ttl": 3600, "comment": "DANE"},
                        {"id": 103, "type": "A", "name": "www", "ipv4": "1.2.3.4", "ttl": 3600, "comment": "web"},
                        {"id": 104, "type": "AAAA", "name": "www", "ipv6": "2001:db8::1", "ttl": 3600},
                        {"id": 105, "type": "CAA", "name": "", "flag": "0", "tag": "issue", "value": "letsencrypt.org", "ttl": 3600},
                        {"id": 106, "type": "CNAME", "name": "blog", "cname": "michibaum.ch", "ttl": 3600},
                        {"id": 107, "type": "MX", "ownername": "", "name": "mail.michibaum.ch", "pref": 10, "ttl": 3600},
                        {"id": 108, "type": "NS", "ownername": "sub", "targetname": "ns1.hosttech.ch", "ttl": 3600},
                        {"id": 109, "type": "PTR", "origin": "4.3.2.1", "name": "smtp.michibaum.ch", "ttl": 3600},
                        {"id": 110, "type": "SRV", "service": "_sip._tls", "priority": 10, "weight": 5, "port": 5061, "target": "sip.michibaum.ch", "ttl": 3600},
                        {"id": 111, "type": "HTTPS", "name": "www", "ttl": 3600, "comment": "future type"}
                      ]
                    }
                """.trimIndent().toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, json.size.toLong())
                exchange.responseBody.use { it.write(json) }
            }
            server.createContext("/api/user/v1/zones") { exchange ->
                val json = """
                    {
                      "data": [
                        {"id": 99, "name": "michibaum.ch", "email": "admin@michibaum.ch", "ttl": 3600, "nameserver": "ns1.hosttech.eu", "dnssec": true, "dnssec_email": "dnssec@michibaum.ch"}
                      ]
                    }
                """.trimIndent().toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, json.size.toLong())
                exchange.responseBody.use { it.write(json) }
            }
            server.start()

            val props = HosttechClientProperties(baseUri = "http://localhost:${server.address.port}")
            val client = configuration.hosttechClient(emptyBuilderProvider(), props)

            val zones = client.getZonesPage("tok", 100, 0)
            assertEquals(1, zones.size)
            assertEquals("dnssec@michibaum.ch", zones.first().dnssecEmail)

            val records = client.getZoneRecords("tok", "99")
            assertEquals(11, records.size)
            assertInstanceOf(HosttechRecord.TXT::class.java, records[0])
            assertInstanceOf(HosttechRecord.TLSA::class.java, records[1])
            assertInstanceOf(HosttechRecord.A::class.java, records[2])
            assertInstanceOf(HosttechRecord.AAAA::class.java, records[3])
            assertInstanceOf(HosttechRecord.CAA::class.java, records[4])
            assertInstanceOf(HosttechRecord.CNAME::class.java, records[5])
            assertInstanceOf(HosttechRecord.MX::class.java, records[6])
            assertInstanceOf(HosttechRecord.NS::class.java, records[7])
            assertInstanceOf(HosttechRecord.PTR::class.java, records[8])
            assertInstanceOf(HosttechRecord.SRV::class.java, records[9])
            assertInstanceOf(HosttechRecord.Unknown::class.java, records[10])
            assertEquals("HTTPS", records[10].type)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `HosttechClient isolates Bearer headers across concurrent virtual threads and handles 404 delete idempotently`() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        try {
            server.createContext("/api/user/v1/zones") { exchange ->
                val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty().removePrefix("Bearer ")
                val path = exchange.requestURI.path
                when {
                    exchange.requestMethod == "GET" && path == "/api/user/v1/zones" -> {
                        val json = """{"data":[{"id":1,"name":"$auth.ch"}]}""".toByteArray()
                        exchange.responseHeaders.add("Content-Type", "application/json")
                        exchange.sendResponseHeaders(200, json.size.toLong())
                        exchange.responseBody.use { it.write(json) }
                    }
                    exchange.requestMethod == "DELETE" && path.endsWith("/404") -> {
                        exchange.sendResponseHeaders(404, -1)
                        exchange.close()
                    }
                    exchange.requestMethod == "DELETE" -> {
                        exchange.sendResponseHeaders(204, -1)
                        exchange.close()
                    }
                    else -> {
                        exchange.sendResponseHeaders(503, -1)
                        exchange.close()
                    }
                }
            }
            server.start()

            val client = HosttechClient(
                RestClient.builder(),
                HosttechClientProperties(baseUri = "http://localhost:${server.address.port}")
            )

            Executors.newVirtualThreadPerTaskExecutor().use { executor ->
                val futures = (1..30).map { idx ->
                    val token = "user-token-$idx"
                    executor.submit<String> {
                        client.getZonesPage(token, 100, 0).single().name!!
                    }
                }
                futures.forEachIndexed { idx, future ->
                    assertEquals("user-token-${idx + 1}.ch", future.get())
                }
            }

            assertTrue(client.deleteZoneRecord("secret-tok", "1", 200))
            assertFalse(client.deleteZoneRecord("secret-tok", "1", 404))

            val upstreamEx = assertThrows(UpstreamHosttechException::class.java) {
                client.getZoneRecords("super-secret-token", "1")
            }
            assertEquals(503, upstreamEx.upstreamStatus)
            assertNotNull(upstreamEx.cause)
            assertFalse(upstreamEx.message.orEmpty().contains("super-secret-token"))
            assertFalse(upstreamEx.cause?.message.orEmpty().contains("super-secret-token"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `HosttechClient preserves root cause on connection failure without leaking token`() {
        val closedPortServer = HttpServer.create(InetSocketAddress(0), 0)
        val unusedPort = closedPortServer.address.port
        closedPortServer.stop(0)

        val client = HosttechClient(
            RestClient.builder(),
            HosttechClientProperties(
                baseUri = "http://127.0.0.1:$unusedPort",
                connectTimeout = Duration.ofSeconds(1),
                readTimeout = Duration.ofSeconds(1)
            )
        )

        val ex = assertThrows(UpstreamHosttechException::class.java) {
            client.verifyToken("never-leak-this-token")
        }
        assertNull(ex.upstreamStatus)
        assertNotNull(ex.cause)
        assertFalse(ex.message.orEmpty().contains("never-leak-this-token"))
        assertFalse(ex.cause?.message.orEmpty().contains("never-leak-this-token"))
    }
}
