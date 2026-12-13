package com.michibaum.authentication_service.app.authentication

data class AuthenticationResponse(
    val username: String,
    val accessToken: String,
    val refreshToken: String
)
