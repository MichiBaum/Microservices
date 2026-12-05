package com.michibaum.gatewayservice.config

import com.michibaum.authentication_library.public_endpoints.PublicEndpointResolver
import com.michibaum.authentication_library.security.ServletAuthenticationFilter
import com.michibaum.permission_library.Permissions
import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.AuthenticationConverter
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.security.web.util.matcher.NegatedRequestMatcher
import org.springframework.security.web.util.matcher.OrRequestMatcher


@Configuration
@EnableWebSecurity
@EnableMethodSecurity
class SecurityConfiguration {

    @Bean
    fun authenticationFilter(
        authenticationManager: AuthenticationManager,
        authenticationConverters: List<AuthenticationConverter>,
        publicEndpointResolver: ObjectProvider<PublicEndpointResolver>
    ): ServletAuthenticationFilter {
        val actuatorMatcher = OrRequestMatcher(
            PathPatternRequestMatcher.withDefaults().matcher("/actuator"),
            PathPatternRequestMatcher.withDefaults().matcher("/actuator/**")
        )
        return ServletAuthenticationFilter(
            authenticationManager = authenticationManager,
            converters = authenticationConverters,
            publicEndpointResolver = publicEndpointResolver.ifAvailable,
            ignoreFailureMatcher = NegatedRequestMatcher(actuatorMatcher)
        )
    }

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        authenticationFilter: ServletAuthenticationFilter,
        publicEndpointResolver: PublicEndpointResolver,
        corsConfigurationSource: DynamicGatewayCorsConfigurationSource
    ): SecurityFilterChain {
        val publicEndpoints = publicEndpointResolver.run()
        return http
            .cors { corsSpec ->
                corsSpec.configurationSource(corsConfigurationSource)
            }
            .authorizeHttpRequests { authorizeHttpRequests ->
                authorizeHttpRequests
                    .requestMatchers(*publicEndpoints.map { it.requestMatcher}.toTypedArray()).permitAll()
                    .requestMatchers(
                        "/actuator",
                        "/actuator/**"
                    ).hasAnyAuthority(Permissions.ADMIN_SERVICE.name)
                    .anyRequest().permitAll()
            }
            .addFilterBefore(authenticationFilter, UsernamePasswordAuthenticationFilter::class.java)
            .httpBasic { httpBasicSpec -> httpBasicSpec.disable() }
            .formLogin { formLoginSpec -> formLoginSpec.disable() }
            .csrf { csrfSpec -> csrfSpec.disable() }
            .logout { logoutSpec -> logoutSpec.disable() }
            .anonymous { anonymousSpec -> anonymousSpec.disable() }
            .sessionManagement { sessionManagementSpec -> sessionManagementSpec.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .exceptionHandling { exceptionHandling ->
                exceptionHandling.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
            }
            .build()
    }

}