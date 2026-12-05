package com.michibaum.authentication_library.public_endpoints

import com.michibaum.authentication_library.AuthenticationEndpoints
import com.michibaum.authentication_library.PublicKeyDto
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class SampleAuthEndpointsController : AuthenticationEndpoints {

    override fun publicKey(): PublicKeyDto = PublicKeyDto("RSA", ByteArray(0))

    @PublicEndpoint
    @PostMapping(value = ["/api/sample-public"])
    fun samplePublic(): String = "ok"
}

class PublicEndpointResolverUT {

    @Test
    fun `discovers PublicEndpoint annotations declared on implemented interfaces and controller methods`() {
        val resolver = PublicEndpointResolver(
            PublicEndpoint::class.java,
            SampleAuthEndpointsController::class.java.packageName
        )

        val endpoints = resolver.run()

        assertTrue(
            endpoints.any { it.rawPath == "/api/getAuthDetails" && it.httpMethod == HttpMethod.GET },
            "Expected /api/getAuthDetails from AuthenticationEndpoints interface to be resolved as public"
        )
        assertTrue(
            endpoints.any { it.rawPath == "/api/sample-public" && it.httpMethod == HttpMethod.POST },
            "Expected /api/sample-public from controller method to be resolved as public"
        )
    }
}
