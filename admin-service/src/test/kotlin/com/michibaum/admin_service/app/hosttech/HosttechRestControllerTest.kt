package com.michibaum.admin_service.app.hosttech

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.michibaum.admin_service.app.hosttech.client.HosttechZone
import com.michibaum.admin_service.app.hosttech.dto.AcmeCleanupResultDto
import com.michibaum.authentication_library.security.jwt.JwtAuthentication
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders

class HosttechRestControllerTest {

    private val hosttechDomainService = mockk<HosttechDomainService>()
    private val hosttechTokenStore = mockk<HosttechTokenStore>()
    private val controller = HosttechRestController(hosttechDomainService, hosttechTokenStore)
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build()
    }

    private fun jwtAuthFor(userId: String): JwtAuthentication {
        val rawJwt = JWT.create()
            .withSubject("admin")
            .withClaim("userId", userId)
            .sign(Algorithm.none())
        val userDetails = org.springframework.security.core.userdetails.User(
            "admin",
            "",
            listOf(SimpleGrantedAuthority("ADMIN_SERVICE"))
        )
        return JwtAuthentication(rawJwt, userDetails)
    }

    @Test
    fun `tokenStatus returns configured flag for authenticated userId`() {
        every { hosttechTokenStore.isConfigured("user-42") } returns true

        mockMvc.perform(
            get("/api/hosttech/token/status")
                .principal(jwtAuthFor("user-42"))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.configured").value(true))
    }

    @Test
    fun `saveToken verifies and saves token returning 204`() {
        every { hosttechDomainService.verifyAndSaveToken("user-42", "ht-token") } returns Unit

        mockMvc.perform(
            put("/api/hosttech/token")
                .principal(jwtAuthFor("user-42"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"token":"ht-token"}""")
        ).andExpect(status().isNoContent)

        verify(exactly = 1) { hosttechDomainService.verifyAndSaveToken("user-42", "ht-token") }
    }

    @Test
    fun `saveToken returns 400 with INVALID_HOSTTECH_TOKEN when Hosttech rejects token`() {
        every {
            hosttechDomainService.verifyAndSaveToken("user-42", "bad-token")
        } throws InvalidHosttechTokenException("Hosttech rejected the provided API token.")

        mockMvc.perform(
            put("/api/hosttech/token")
                .principal(jwtAuthFor("user-42"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"token":"bad-token"}""")
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.code").value("INVALID_HOSTTECH_TOKEN"))
    }

    @Test
    fun `removeToken removes user token returning 204`() {
        every { hosttechTokenStore.remove("user-42") } returns Unit

        mockMvc.perform(
            delete("/api/hosttech/token")
                .principal(jwtAuthFor("user-42"))
        ).andExpect(status().isNoContent)

        verify(exactly = 1) { hosttechTokenStore.remove("user-42") }
    }

    @Test
    fun `allZones returns 428 when user has not configured a token`() {
        every { hosttechDomainService.getAllZonesForUser("user-42") } throws MissingHosttechTokenException()

        mockMvc.perform(
            get("/api/hosttech/zones")
                .principal(jwtAuthFor("user-42"))
        )
            .andExpect(status().isPreconditionRequired)
            .andExpect(jsonPath("$.code").value("HOSTTECH_TOKEN_REQUIRED"))
    }

    @Test
    fun `allZones returns mapped ZoneDtos for authenticated user`() {
        val zone = HosttechZone(
            id = 1,
            name = "michibaum.ch",
            email = "admin@michibaum.ch",
            ttl = 3600,
            nameserver = "ns1.hosttech.eu",
            dnssec = true
        )
        every { hosttechDomainService.getAllZonesForUser("user-42") } returns listOf(zone)

        mockMvc.perform(
            get("/api/hosttech/zones")
                .principal(jwtAuthFor("user-42"))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(1))
            .andExpect(jsonPath("$[0].name").value("michibaum.ch"))
            .andExpect(jsonPath("$[0].dnssec").value(true))
    }

    @Test
    fun `removeAllAcmeChallengeRecords delegates to user-scoped service returning 200 and summary DTO`() {
        every {
            hosttechDomainService.removeAllAcmeChallengeRecordsForUser("user-42")
        } returns AcmeCleanupResultDto(scannedZones = 4, deletedRecords = 2, failedZones = listOf("broken.ch"))

        mockMvc.perform(
            post("/api/hosttech/remove-acme-challenge-records")
                .principal(jwtAuthFor("user-42"))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.scannedZones").value(4))
            .andExpect(jsonPath("$.deletedRecords").value(2))
            .andExpect(jsonPath("$.failedZones[0]").value("broken.ch"))

        verify(exactly = 1) { hosttechDomainService.removeAllAcmeChallengeRecordsForUser("user-42") }
    }

    @Test
    fun `allZones returns 502 when upstream Hosttech fails`() {
        every {
            hosttechDomainService.getAllZonesForUser("user-42")
        } throws UpstreamHosttechException("Hosttech API request failed (status 503).", 503)

        mockMvc.perform(
            get("/api/hosttech/zones")
                .principal(jwtAuthFor("user-42"))
        )
            .andExpect(status().isBadGateway)
            .andExpect(jsonPath("$.code").value("HOSTTECH_UPSTREAM_ERROR"))
    }

    @Test
    fun `endpoints return 401 when principal is missing`() {
        mockMvc.perform(get("/api/hosttech/zones"))
            .andExpect(status().isUnauthorized)
    }
}
