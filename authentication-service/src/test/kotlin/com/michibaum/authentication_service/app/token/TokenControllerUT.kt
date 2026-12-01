package com.michibaum.authentication_service.app.token

import com.michibaum.authentication_service.app.basic_authentication.AuthenticationResponse
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

class TokenControllerUT {

    private val refreshTokenService: RefreshTokenService = mockk()
    private val controller = TokenController(refreshTokenService)

    @Test
    fun `should return 200 with rotated tokens when refresh succeeds`() {
        val expected = AuthenticationResponse("alice", "new-access", "new-refresh")
        every { refreshTokenService.refresh("valid-refresh") } returns RefreshResult.Success(expected)

        val response = controller.refresh(RefreshTokenRequest("valid-refresh"))

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals(expected, response.body)
    }

    @Test
    fun `should return 401 when refresh token is invalid or revoked`() {
        every { refreshTokenService.refresh("bad-refresh") } returns RefreshResult.Unauthorized

        val response = controller.refresh(RefreshTokenRequest("bad-refresh"))

        assertEquals(HttpStatus.UNAUTHORIZED, response.statusCode)
    }

    @Test
    fun `should return 503 when downstream usermanagement service is unavailable`() {
        every { refreshTokenService.refresh("valid-refresh") } returns RefreshResult.ServiceUnavailable

        val response = controller.refresh(RefreshTokenRequest("valid-refresh"))

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.statusCode)
    }

    @Test
    fun `should return 204 no content and delegate revocation on logout`() {
        justRun { refreshTokenService.logout("valid-refresh") }

        val response = controller.logout(LogoutRequest("valid-refresh"))

        assertEquals(HttpStatus.NO_CONTENT, response.statusCode)
        verify(exactly = 1) { refreshTokenService.logout("valid-refresh") }
    }
}
