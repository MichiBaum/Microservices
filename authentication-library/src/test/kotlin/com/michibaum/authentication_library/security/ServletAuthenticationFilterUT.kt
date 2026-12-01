package com.michibaum.authentication_library.security

import com.michibaum.authentication_library.public_endpoints.PublicEndpointDetails
import com.michibaum.authentication_library.public_endpoints.PublicEndpointResolver
import com.michibaum.authentication_library.security.jwt.InvalidJwtException
import jakarta.servlet.FilterChain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.http.HttpStatus
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.AuthenticationConverter
import org.springframework.web.bind.annotation.RequestMethod

class ServletAuthenticationFilterUT {

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `should continue filter chain unauthenticated when invalid token hits public endpoint`() {
        val authenticationManager = mock(AuthenticationManager::class.java)
        val converter = AuthenticationConverter { throw InvalidJwtException("Expired JWT") }
        val publicEndpointResolver = mock(PublicEndpointResolver::class.java)
        `when`(publicEndpointResolver.run()).thenReturn(
            listOf(PublicEndpointDetails("/api/auth/refresh", RequestMethod.POST))
        )

        val filter = ServletAuthenticationFilter(
            authenticationManager = authenticationManager,
            converters = listOf(converter),
            publicEndpointResolver = publicEndpointResolver
        )

        val request = MockHttpServletRequest("POST", "/api/auth/refresh").apply {
            servletPath = "/api/auth/refresh"
        }
        val response = MockHttpServletResponse()
        val filterChain = mock(FilterChain::class.java)

        filter.doFilter(request, response, filterChain)

        verify(filterChain).doFilter(request, response)
        assertEquals(HttpStatus.OK.value(), response.status)
        assertNull(SecurityContextHolder.getContext().authentication)
    }

    @Test
    fun `should return 401 unauthorized when invalid token hits protected endpoint`() {
        val authenticationManager = mock(AuthenticationManager::class.java)
        val converter = AuthenticationConverter { throw InvalidJwtException("Expired JWT") }
        val publicEndpointResolver = mock(PublicEndpointResolver::class.java)
        `when`(publicEndpointResolver.run()).thenReturn(
            listOf(PublicEndpointDetails("/api/auth/refresh", RequestMethod.POST))
        )

        val filter = ServletAuthenticationFilter(
            authenticationManager = authenticationManager,
            converters = listOf(converter),
            publicEndpointResolver = publicEndpointResolver
        )

        val request = MockHttpServletRequest("POST", "/api/basic-authentication/change-password").apply {
            servletPath = "/api/basic-authentication/change-password"
        }
        val response = MockHttpServletResponse()
        val filterChain = mock(FilterChain::class.java)

        filter.doFilter(request, response, filterChain)

        verify(filterChain, never()).doFilter(request, response)
        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.status)
    }
}
