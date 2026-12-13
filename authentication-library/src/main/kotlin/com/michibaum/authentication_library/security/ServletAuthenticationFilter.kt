package com.michibaum.authentication_library.security

import com.michibaum.authentication_library.public_endpoints.PublicEndpointResolver
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.core.Authentication
import org.springframework.security.core.AuthenticationException
import org.springframework.security.core.context.SecurityContext
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.context.SecurityContextHolderStrategy
import org.springframework.security.web.authentication.AuthenticationConverter
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler
import org.springframework.security.web.authentication.AuthenticationFailureHandler
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.security.web.util.matcher.RequestMatcher
import org.springframework.web.filter.OncePerRequestFilter
import java.io.IOException

open class ServletAuthenticationFilter(
    private val authenticationManager: AuthenticationManager,
    private val converters: List<AuthenticationConverter>,
    private val publicEndpointResolver: PublicEndpointResolver? = null,
    private val ignoreFailureMatcher: RequestMatcher? = null
): OncePerRequestFilter() {

    private val securityContextHolderStrategy: SecurityContextHolderStrategy = SecurityContextHolder.getContextHolderStrategy()

    private val failureHandler: AuthenticationFailureHandler = AuthenticationEntryPointFailureHandler(
        HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)
    )

    private val securityContextRepository: SecurityContextRepository = RequestAttributeSecurityContextRepository()

    private val publicMatchers: List<RequestMatcher> by lazy {
        publicEndpointResolver?.run()?.map { it.requestMatcher }.orEmpty()
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        try {
            val authenticationResult: Authentication? = getAuthentication(request)

            if (authenticationResult == null) {
                filterChain.doFilter(request, response)
                return
            }

            successfulAuthentication(request, response, filterChain, authenticationResult)
        } catch (ex: AuthenticationException) {
            if (shouldIgnoreAuthenticationFailure(request)) {
                this.securityContextHolderStrategy.clearContext()
                filterChain.doFilter(request, response)
            } else {
                unsuccessfulAuthentication(request, response, ex)
            }
        }
    }

    private fun shouldIgnoreAuthenticationFailure(request: HttpServletRequest): Boolean {
        return publicMatchers.any { matcher -> matcher.matches(request) } ||
            ignoreFailureMatcher?.matches(request) == true
    }

    open fun getAuthentication(request: HttpServletRequest): Authentication? {
        return converters.mapNotNull { converter: AuthenticationConverter -> converter.convert(request) }
            .firstNotNullOfOrNull { authentication -> authenticationManager.authenticate(authentication) }
    }

    @Throws(IOException::class, ServletException::class)
    private fun unsuccessfulAuthentication(
        request: HttpServletRequest,
        response: HttpServletResponse,
        failed: AuthenticationException,
    ) {
        this.securityContextHolderStrategy.clearContext()
        this.failureHandler.onAuthenticationFailure(request, response, failed)
    }

    @Throws(IOException::class, ServletException::class)
    private fun successfulAuthentication(
        request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain,
        authentication: Authentication,
    ) {
        val context: SecurityContext = this.securityContextHolderStrategy.createEmptyContext().apply {
            this.authentication = authentication
        }
        this.securityContextHolderStrategy.context = context
        this.securityContextRepository.saveContext(context, request, response)
        chain.doFilter(request, response)
    }

}