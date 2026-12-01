package com.michibaum.authentication_service.app.basic_authentication

data class AuthenticationResponse(
    val username: String,
    val accessToken: String,
    val refreshToken: String
)
