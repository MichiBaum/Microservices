package com.michibaum.authentication_library

import com.michibaum.authentication_library.public_endpoints.PublicEndpoint
import org.springframework.web.bind.annotation.GetMapping

interface AuthenticationEndpoints {
    @PublicEndpoint
    @GetMapping(value = ["/api/getAuthDetails"])
    fun publicKey(): PublicKeyDto
}