package com.michibaum.authentication_library

import com.auth0.jwt.JWT
import com.auth0.jwt.interfaces.DecodedJWT
import com.michibaum.permission_library.Permissions

class JwsWrapper(payload: String) {

    private val jws: DecodedJWT = JWT.decode(payload)

    fun getUserId(): String {
        return getUserIdOrNull() ?: throw NullPointerException("Claim 'userId' is missing or not a string")
    }

    fun getUserIdOrNull(): String? {
        return jws
            .getClaim("userId")
            .asString()
    }

    fun getUsername(): String? {
        return jws.subject
    }

    fun getPermissions(): List<Permissions> {
        return jws
            .getClaim("permissions")
            .asArray(String::class.java)
            ?.map { Permissions.valueOf(it) }
            ?: emptyList()
    }

    fun getTokenTypeOrNull(): String? {
        return jws
            .getClaim("token_type")
            .asString()
    }

    fun getJwtIdOrNull(): String? {
        return jws.id
    }

}