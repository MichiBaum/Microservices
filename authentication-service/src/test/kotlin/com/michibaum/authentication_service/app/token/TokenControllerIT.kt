package com.michibaum.authentication_service.app.token

import com.michibaum.authentication_service.TestcontainersConfiguration
import com.michibaum.authentication_service.app.authentication.AuthenticationResponse
import com.michibaum.authentication_service.app.basic_authentication.AuthenticationDto
import com.michibaum.authentication_service.app.basic_authentication.ChangePasswordDto
import com.michibaum.authentication_service.database.UserCredentials
import com.michibaum.authentication_service.database.UserCredentialsRepository
import com.michibaum.usermanagement_library.UserDetailsDto
import com.michibaum.usermanagement_library.UsermanagementClient
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.ObjectMapper

@SpringBootTest
@AutoConfigureMockMvc
@TestcontainersConfiguration
class TokenControllerIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var userCredentialsRepository: UserCredentialsRepository

    @Autowired
    lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @MockitoBean
    lateinit var usermanagementClient: UsermanagementClient

    private fun seedUserAndLogin(
        username: String = "token_it_user",
        password: String = "StrongPassword123!",
        userId: String = "aaaa1111-bbbb-2222-cccc-333344445555"
    ): AuthenticationResponse {
        userCredentialsRepository.save(
            UserCredentials(
                userId = userId,
                username = username,
                passwordHash = requireNotNull(passwordEncoder.encode(password)),
                enabled = true
            )
        )
        `when`(usermanagementClient.getUserDetailsById(userId)).thenReturn(
            UserDetailsDto(id = userId, permissions = setOf("CHESS_SERVICE"))
        )

        val loginResult = mockMvc.perform(
            post("/api/basic-authentication/authenticate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(AuthenticationDto(username, password)))
        )
            .andExpect(status().isOk)
            .andReturn()

        return objectMapper.readValue(loginResult.response.contentAsString, AuthenticationResponse::class.java)
    }

    @Test
    fun `should refresh tokens even if stale invalid Bearer header is attached to public refresh endpoint`() {
        val initialTokens = seedUserAndLogin()

        val refreshResult = mockMvc.perform(
            post("/api/auth/refresh")
                .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.invalid.jwt")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(RefreshTokenRequest(initialTokens.refreshToken)))
        )
            .andExpectAll(
                status().isOk,
                jsonPath("$.username").value("token_it_user"),
                jsonPath("$.accessToken").isNotEmpty,
                jsonPath("$.refreshToken").isNotEmpty
            )
            .andReturn()

        val rotated = objectMapper.readValue(refreshResult.response.contentAsString, AuthenticationResponse::class.java)
        assertNotEquals(initialTokens.accessToken, rotated.accessToken)
        assertNotEquals(initialTokens.refreshToken, rotated.refreshToken)
    }

    @Test
    fun `should allow 3 concurrent tabs replaying initial refresh token within grace window`() {
        val initialTokens = seedUserAndLogin()
        val payload = objectMapper.writeValueAsString(RefreshTokenRequest(initialTokens.refreshToken))

        repeat(3) {
            mockMvc.perform(
                post("/api/auth/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload)
            )
                .andExpectAll(
                    status().isOk,
                    jsonPath("$.accessToken").isNotEmpty,
                    jsonPath("$.refreshToken").isNotEmpty
                )
        }
    }

    @Test
    fun `should reject refresh token when used as Bearer access token on protected endpoint`() {
        val initialTokens = seedUserAndLogin()

        mockMvc.perform(
            post("/api/basic-authentication/change-password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer ${initialTokens.refreshToken}")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(ChangePasswordDto("StrongPassword123!", "NewStrongPassword456!")))
        )
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `should revoke refresh tokens when password is changed`() {
        val initialTokens = seedUserAndLogin()

        mockMvc.perform(
            post("/api/basic-authentication/change-password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer ${initialTokens.accessToken}")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(ChangePasswordDto("StrongPassword123!", "NewStrongPassword456!")))
        )
            .andExpect(status().isNoContent)

        mockMvc.perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(RefreshTokenRequest(initialTokens.refreshToken)))
        )
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `should revoke refresh token family on logout`() {
        val initialTokens = seedUserAndLogin()

        mockMvc.perform(
            post("/api/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(LogoutRequest(initialTokens.refreshToken)))
        )
            .andExpect(status().isNoContent)

        mockMvc.perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(RefreshTokenRequest(initialTokens.refreshToken)))
        )
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `should reject oversized refresh token payload with 400 Bad Request`() {
        val oversized = "a".repeat(4097)

        mockMvc.perform(
            post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(RefreshTokenRequest(oversized)))
        )
            .andExpect(status().isBadRequest)

        mockMvc.perform(
            post("/api/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(LogoutRequest(oversized)))
        )
            .andExpect(status().isBadRequest)
    }
}
