package com.michibaum.authentication_library

object JwtClaimConstants {
    const val ISSUER = "authentication-service"
    const val TOKEN_TYPE_CLAIM = "token_type"
    const val TOKEN_TYPE_ACCESS = "access"
    const val TOKEN_TYPE_REFRESH = "refresh"
    const val TOKEN_TYPE_SERVICE = "service"
    const val USER_ID_CLAIM = "userId"
    const val PERMISSIONS_CLAIM = "permissions"
    const val ISSUED_AT_MS_CLAIM = "iat_ms"
}
