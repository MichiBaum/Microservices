package com.michibaum.authentication_library.security.jwt

import com.michibaum.authentication_library.JwsWrapper
import com.michibaum.authentication_library.JwtClaimConstants
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders
import org.springframework.security.core.Authentication
import org.springframework.security.core.AuthenticationException
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.web.authentication.AuthenticationConverter

class JwtAuthenticationConverter: AuthenticationConverter {
    override fun convert(request: HttpServletRequest): Authentication? {
        val token = getToken(request) ?: return null
        return try {
            val jws = JwsWrapper(token)
            if (jws.getTokenTypeOrNull() == JwtClaimConstants.TOKEN_TYPE_REFRESH) {
                throw InvalidJwtException("Refresh token cannot be used for authentication")
            }
            JwtAuthentication(token, createUserDetails(jws))
        } catch (ex: AuthenticationException) {
            throw ex
        } catch (ex: Exception) {
            throw InvalidJwtException("Invalid JWT token", ex)
        }
    }

    fun getToken(request: HttpServletRequest): String? {
        val header = request.getHeader(HttpHeaders.AUTHORIZATION)
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring("Bearer ".length)
        }

        request.cookies?.forEach { cookie ->
            if (cookie.name == "Authentication") {
                return cookie.value
            }
        }

        return null
    }

    private fun createUserDetails(jws: JwsWrapper): UserDetails {
        val username: String = jws.getUsername() ?: ""
        return User.builder()
            .username(username)
            .authorities(createAuthorities(jws))
            .password("")
            .build()
    }

    private fun createAuthorities(jws: JwsWrapper): List<SimpleGrantedAuthority> {
        return jws.getPermissions()
            .map { permission -> "$permission" }
            .distinct()
            .map { permission: String -> SimpleGrantedAuthority(permission) }
    }

}