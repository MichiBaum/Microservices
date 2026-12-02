package com.michibaum.admin_service.app.domain

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.SerializationFeature
import com.michibaum.admin_service.app.domain.model.*
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.net.URI
import java.net.http.HttpRequest
import java.time.Duration

class HosttechConfigurationTest {

    private val configuration = HosttechConfiguration()

    @AfterEach
    fun tearDown() {
        HosttechAuthContext.clear()
    }

    @Test
    fun `hosttechApiClient configures baseUri and explicit HTTP timeouts`() {
        val client = configuration.hosttechApiClient()

        assertEquals("https://api.ns1.hosttech.eu", client.baseUri)
        assertEquals(Duration.ofSeconds(10), client.connectTimeout)
        assertEquals(Duration.ofSeconds(30), client.readTimeout)
        assertEquals(Duration.ofSeconds(10), client.httpClient.connectTimeout().orElse(null))
    }

    @Test
    fun `hosttechApiClient uses OpenAPI default ObjectMapper configuration`() {
        val mapper = configuration.hosttechApiClient().objectMapper

        assertFalse(mapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES))
        assertFalse(mapper.isEnabled(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS))
        assertTrue(mapper.isEnabled(SerializationFeature.WRITE_ENUMS_USING_TO_STRING))
        assertTrue(mapper.isEnabled(DeserializationFeature.READ_ENUMS_USING_TO_STRING))
        assertTrue(mapper.registeredModuleIds.any { it.toString().contains("jackson-datatype-jsr310") || it.toString().contains("JavaTimeModule") })
        assertTrue(mapper.registeredModuleIds.any { it.toString().contains("JsonNullableModule") })
    }

    @Test
    fun `hosttechApiClient requestInterceptor attaches Bearer token only when present in context`() {
        val client = configuration.hosttechApiClient()
        val interceptor = client.requestInterceptor
        assertNotNull(interceptor)

        val unauthenticatedBuilder = HttpRequest.newBuilder(URI.create("https://api.ns1.hosttech.eu/api/user/v1/zones"))
        interceptor.accept(unauthenticatedBuilder)
        assertTrue(unauthenticatedBuilder.build().headers().firstValue("Authorization").isEmpty)

        HosttechAuthContext.withToken("secret-token") {
            val authenticatedBuilder = HttpRequest.newBuilder(URI.create("https://api.ns1.hosttech.eu/api/user/v1/zones"))
            interceptor.accept(authenticatedBuilder)
            assertEquals(
                "Bearer secret-token",
                authenticatedBuilder.build().headers().firstValue("Authorization").orElse(null)
            )
        }
    }

    @Test
    fun `hosttechApiClient ObjectMapper unambiguously deserializes all 10 Record types`() {
        val mapper = configuration.hosttechApiClient().objectMapper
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
                {"id": 110, "type": "SRV", "service": "_sip._tls", "priority": 10, "weight": 5, "port": 5061, "target": "sip.michibaum.ch", "ttl": 3600}
              ]
            }
        """.trimIndent()

        val response = mapper.readValue(
            json,
            object : TypeReference<ApiUserV1ZonesZoneIdRecordsGet200Response>() {}
        )

        val records = response.data.orEmpty()
        assertEquals(10, records.size)
        assertInstanceOf(TXTRecord::class.java, records[0].actualInstance)
        assertInstanceOf(TLSARecord::class.java, records[1].actualInstance)
        assertInstanceOf(ARecord::class.java, records[2].actualInstance)
        assertInstanceOf(AAAARecord::class.java, records[3].actualInstance)
        assertInstanceOf(CAARecord::class.java, records[4].actualInstance)
        assertInstanceOf(CNAMERecord::class.java, records[5].actualInstance)
        assertInstanceOf(MXRecord::class.java, records[6].actualInstance)
        assertInstanceOf(NSRecord::class.java, records[7].actualInstance)
        assertInstanceOf(PTRRecord::class.java, records[8].actualInstance)
        assertInstanceOf(SRVRecord::class.java, records[9].actualInstance)
    }

    @Test
    fun `hosttechApiClient ObjectMapper rejects missing or unsupported Record type`() {
        val mapper = configuration.hosttechApiClient().objectMapper

        assertThrows(com.fasterxml.jackson.databind.JsonMappingException::class.java) {
            mapper.readValue("""{"id": 1, "name": "www"}""", Record::class.java)
        }
        assertThrows(com.fasterxml.jackson.databind.JsonMappingException::class.java) {
            mapper.readValue("""{"id": 1, "type": "UNKNOWN", "name": "www"}""", Record::class.java)
        }
    }

    @Test
    fun `hosttechApiClient ObjectMapper deserializes ApiUserV1MeGet200Response from both object and array data`() {
        val mapper = configuration.hosttechApiClient().objectMapper

        val fromObject = mapper.readValue(
            """{"data":{"id":7,"name":"Michi","username":"michi"}}""",
            ApiUserV1MeGet200Response::class.java
        )
        assertEquals(1, fromObject.data?.size)
        assertEquals(7, fromObject.data?.first()?.id)

        val fromArray = mapper.readValue(
            """{"data":[{"id":7,"name":"Michi","username":"michi"}]}""",
            ApiUserV1MeGet200Response::class.java
        )
        assertEquals(1, fromArray.data?.size)
        assertEquals("Michi", fromArray.data?.first()?.name)
    }
}
