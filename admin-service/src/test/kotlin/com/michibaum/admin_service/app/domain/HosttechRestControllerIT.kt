package com.michibaum.admin_service.app.domain

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.michibaum.admin_service.app.domain.dto.HosttechTokenStatusDto
import com.michibaum.admin_service.app.domain.dto.SaveHosttechTokenRequestDto
import com.michibaum.admin_service.app.domain.dto.ZoneDto
import com.michibaum.authentication_library.JwsValidationSuccess
import com.michibaum.authentication_library.security.jwt.JwsValidator
import com.michibaum.permission_library.Permissions
import com.sun.net.httpserver.HttpServer
import io.fabric8.kubernetes.client.KubernetesClient
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.resttestclient.TestRestTemplate
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.net.InetSocketAddress

@AutoConfigureTestRestTemplate
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "spring.boot.admin.service.username=admin_username",
        "spring.boot.admin.service.password=admin_password"
    ]
)
class HosttechRestControllerIT {

    companion object {
        private val stubServer: HttpServer = HttpServer.create(InetSocketAddress(0), 0).apply {
            createContext("/api/user/v1/me") { exchange ->
                val auth = exchange.requestHeaders.getFirst("Authorization")
                if (auth == "Bearer token-alice" || auth == "Bearer token-bob") {
                    val body = """{"data":{"id":1,"name":"Valid User"}}""".toByteArray()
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
            createContext("/api/user/v1/zones") { exchange ->
                val auth = exchange.requestHeaders.getFirst("Authorization")
                val body = when (auth) {
                    "Bearer token-alice" -> """{"data":[{"id":1,"name":"alice.ch","email":"a@alice.ch","ttl":3600,"nameserver":"ns1.hosttech.eu","dnssec":true}]}"""
                    "Bearer token-bob" -> """{"data":[{"id":2,"name":"bob.ch","email":"b@bob.ch","ttl":3600,"nameserver":"ns1.hosttech.eu","dnssec":false}]}"""
                    else -> null
                }
                if (body != null) {
                    val bytes = body.toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                } else {
                    val err = """{"message":"Unauthenticated."}""".toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(401, err.size.toLong())
                    exchange.responseBody.use { it.write(err) }
                }
            }
            start()
        }

        @JvmStatic
        @DynamicPropertySource
        fun registerProperties(registry: DynamicPropertyRegistry) {
            registry.add("hosttech.api.base-uri") { "http://localhost:${stubServer.address.port}" }
        }

        @JvmStatic
        @AfterAll
        fun tearDownServer() {
            stubServer.stop(0)
        }
    }

    @Autowired
    lateinit var testRestTemplate: TestRestTemplate

    @MockitoBean
    lateinit var jwsValidator: JwsValidator

    @MockitoBean
    lateinit var kubernetesClient: KubernetesClient

    private fun bearerHeaders(userId: String, permissions: List<String> = listOf(Permissions.ADMIN_SERVICE.name)): HttpHeaders {
        val jwt = JWT.create()
            .withSubject("user-$userId")
            .withClaim("userId", userId)
            .withClaim("permissions", permissions)
            .sign(Algorithm.none())
        return HttpHeaders().apply {
            setBearerAuth(jwt)
            contentType = MediaType.APPLICATION_JSON
        }
    }

    @Test
    fun `unauthenticated request returns 401 and insufficient permission returns 403`() {
        val unauthenticated = testRestTemplate.getForEntity("/api/hosttech/zones", String::class.java)
        assertEquals(HttpStatus.UNAUTHORIZED, unauthenticated.statusCode)

        `when`(jwsValidator.validate(anyString())).thenReturn(JwsValidationSuccess())
        val forbidden = testRestTemplate.exchange(
            "/api/hosttech/zones",
            HttpMethod.GET,
            HttpEntity<Void>(bearerHeaders("user-denied", listOf(Permissions.CHESS_SERVICE.name))),
            String::class.java
        )
        assertEquals(HttpStatus.FORBIDDEN, forbidden.statusCode)
    }

    @Test
    fun `per-user encrypted token lifecycle isolates users verifies against me endpoint and deletes cleanly`() {
        `when`(jwsValidator.validate(anyString())).thenReturn(JwsValidationSuccess())

        val aliceHeaders = bearerHeaders("alice-id")
        val bobHeaders = bearerHeaders("bob-id")

        // 1. Before configuration: status is false and /zones returns 428
        val initialStatus = testRestTemplate.exchange(
            "/api/hosttech/token/status",
            HttpMethod.GET,
            HttpEntity<Void>(aliceHeaders),
            HosttechTokenStatusDto::class.java
        )
        assertEquals(HttpStatus.OK, initialStatus.statusCode)
        assertFalse(initialStatus.body!!.configured)

        val missingZones = testRestTemplate.exchange(
            "/api/hosttech/zones",
            HttpMethod.GET,
            HttpEntity<Void>(aliceHeaders),
            String::class.java
        )
        assertEquals(HttpStatus.PRECONDITION_REQUIRED, missingZones.statusCode)

        // 2. Invalid Hosttech token rejected by /api/user/v1/me returns 400 and is not saved
        val invalidPut = testRestTemplate.exchange(
            "/api/hosttech/token",
            HttpMethod.PUT,
            HttpEntity(SaveHosttechTokenRequestDto("invalid-token"), aliceHeaders),
            String::class.java
        )
        assertEquals(HttpStatus.BAD_REQUEST, invalidPut.statusCode)

        // 3. Alice and Bob save distinct valid tokens
        val alicePut = testRestTemplate.exchange(
            "/api/hosttech/token",
            HttpMethod.PUT,
            HttpEntity(SaveHosttechTokenRequestDto("token-alice"), aliceHeaders),
            Void::class.java
        )
        assertEquals(HttpStatus.NO_CONTENT, alicePut.statusCode)

        val bobPut = testRestTemplate.exchange(
            "/api/hosttech/token",
            HttpMethod.PUT,
            HttpEntity(SaveHosttechTokenRequestDto("token-bob"), bobHeaders),
            Void::class.java
        )
        assertEquals(HttpStatus.NO_CONTENT, bobPut.statusCode)

        val configuredStatus = testRestTemplate.exchange(
            "/api/hosttech/token/status",
            HttpMethod.GET,
            HttpEntity<Void>(aliceHeaders),
            HosttechTokenStatusDto::class.java
        )
        assertTrue(configuredStatus.body!!.configured)

        // 4. Alice sees only alice.ch and Bob sees only bob.ch
        val aliceZones = testRestTemplate.exchange(
            "/api/hosttech/zones",
            HttpMethod.GET,
            HttpEntity<Void>(aliceHeaders),
            Array<ZoneDto>::class.java
        )
        assertEquals(HttpStatus.OK, aliceZones.statusCode)
        assertEquals(listOf("alice.ch"), aliceZones.body!!.map { it.name })

        val bobZones = testRestTemplate.exchange(
            "/api/hosttech/zones",
            HttpMethod.GET,
            HttpEntity<Void>(bobHeaders),
            Array<ZoneDto>::class.java
        )
        assertEquals(HttpStatus.OK, bobZones.statusCode)
        assertEquals(listOf("bob.ch"), bobZones.body!!.map { it.name })

        // 5. Deleting Alice's token leaves Bob unaffected and returns Alice to 428
        val aliceDelete = testRestTemplate.exchange(
            "/api/hosttech/token",
            HttpMethod.DELETE,
            HttpEntity<Void>(aliceHeaders),
            Void::class.java
        )
        assertEquals(HttpStatus.NO_CONTENT, aliceDelete.statusCode)

        val aliceAfterDelete = testRestTemplate.exchange(
            "/api/hosttech/zones",
            HttpMethod.GET,
            HttpEntity<Void>(aliceHeaders),
            String::class.java
        )
        assertEquals(HttpStatus.PRECONDITION_REQUIRED, aliceAfterDelete.statusCode)

        val bobStillWorks = testRestTemplate.exchange(
            "/api/hosttech/zones",
            HttpMethod.GET,
            HttpEntity<Void>(bobHeaders),
            Array<ZoneDto>::class.java
        )
        assertEquals(HttpStatus.OK, bobStillWorks.statusCode)
        assertEquals(listOf("bob.ch"), bobStillWorks.body!!.map { it.name })
    }
}
