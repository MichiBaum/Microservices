package com.michibaum.gatewayservice

import com.michibaum.gateway_discovery.model.CorsMetadata
import com.michibaum.gateway_discovery.model.GatewayServiceMetadata
import com.michibaum.gateway_discovery.model.RouteDefinitionMetadata
import com.michibaum.gatewayservice.config.DynamicGatewayCorsConfigurationSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.resttestclient.TestRestTemplate
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus

@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayServiceApplicationIT {

    @Autowired
    lateinit var applicationContext: ApplicationContext

    @Autowired
    lateinit var testRestTemplate: TestRestTemplate

    @Autowired
    lateinit var corsConfigurationSource: DynamicGatewayCorsConfigurationSource

    @Test
    fun contextLoads() {
        assertNotNull(applicationContext)
    }

    @Test
    fun `enforces host-scoped CORS preflight headers across services`() {
        corsConfigurationSource.rebuild(
            listOf(
                GatewayServiceMetadata(
                    serviceId = "chess-service",
                    routes = listOf(RouteDefinitionMetadata(hosts = listOf("chess.michibaum.*"), order = 0)),
                    cors = CorsMetadata(allowedOriginPatterns = listOf("https://chess-widget.example.com"))
                ),
                GatewayServiceMetadata(
                    serviceId = "music-service",
                    routes = listOf(RouteDefinitionMetadata(hosts = listOf("music.michibaum.*"), order = 0))
                )
            )
        )

        val chessPreflightHeaders = HttpHeaders().apply {
            add("Host", "chess.michibaum.ch")
            add("Origin", "https://chess-widget.example.com")
            add("Access-Control-Request-Method", "GET")
        }
        val chessResponse = testRestTemplate.exchange(
            "/robots.txt",
            HttpMethod.OPTIONS,
            HttpEntity<Void>(chessPreflightHeaders),
            String::class.java
        )
        assertEquals(HttpStatus.OK, chessResponse.statusCode)
        assertEquals(
            "https://chess-widget.example.com",
            chessResponse.headers.accessControlAllowOrigin
        )

        val musicPreflightHeaders = HttpHeaders().apply {
            add("Host", "music.michibaum.ch")
            add("Origin", "https://chess-widget.example.com")
            add("Access-Control-Request-Method", "GET")
        }
        val musicResponse = testRestTemplate.exchange(
            "/robots.txt",
            HttpMethod.OPTIONS,
            HttpEntity<Void>(musicPreflightHeaders),
            String::class.java
        )
        assertEquals(HttpStatus.FORBIDDEN, musicResponse.statusCode)
        assertNull(musicResponse.headers.accessControlAllowOrigin)
    }

    @Test
    fun `stale Authentication cookie or Bearer token does not return 401 on public gateway routes`() {
        val headers = HttpHeaders().apply {
            add(HttpHeaders.COOKIE, "Authentication=not-a-valid-jwt")
            setBearerAuth("also-not-a-valid-jwt")
        }

        val response = testRestTemplate.exchange(
            "/robots.txt",
            HttpMethod.GET,
            HttpEntity<Void>(headers),
            String::class.java
        )

        assertEquals(HttpStatus.OK, response.statusCode)
    }

    @Test
    fun `stale Authentication cookie returns 401 on permission-gated external routes`() {
        val headers = HttpHeaders().apply {
            add("Host", "grafana.michibaum.ch")
            add(HttpHeaders.COOKIE, "Authentication=not-a-valid-jwt")
        }

        val response = testRestTemplate.exchange(
            "/",
            HttpMethod.GET,
            HttpEntity<Void>(headers),
            String::class.java
        )

        assertEquals(HttpStatus.UNAUTHORIZED, response.statusCode)
    }
}