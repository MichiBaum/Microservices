package com.michibaum.websiteservice

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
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
class WebsiteServiceApplicationIT {

    @Autowired
    lateinit var applicationContext: ApplicationContext

    @Autowired
    lateinit var testRestTemplate: TestRestTemplate

    @Test
    fun contextLoads() {
        assertNotNull(applicationContext)
    }

    @Test
    fun `stale Authentication cookie or Bearer token does not return 401 on public SPA routes`() {
        val headers = HttpHeaders().apply {
            add(HttpHeaders.COOKIE, "Authentication=not-a-valid-jwt")
            setBearerAuth("also-not-a-valid-jwt")
        }

        for (path in listOf("/", "/login")) {
            val response = testRestTemplate.exchange(
                path,
                HttpMethod.GET,
                HttpEntity<Void>(headers),
                String::class.java
            )
            assertNotEquals(HttpStatus.UNAUTHORIZED, response.statusCode)
            assertNotEquals(HttpStatus.FORBIDDEN, response.statusCode)
        }
    }

    @Test
    fun `stale Authentication cookie returns 401 on actuator endpoints`() {
        val headers = HttpHeaders().apply {
            add(HttpHeaders.COOKIE, "Authentication=not-a-valid-jwt")
        }

        val response = testRestTemplate.exchange(
            "/actuator/info",
            HttpMethod.GET,
            HttpEntity<Void>(headers),
            String::class.java
        )

        assertEquals(HttpStatus.UNAUTHORIZED, response.statusCode)
    }
}