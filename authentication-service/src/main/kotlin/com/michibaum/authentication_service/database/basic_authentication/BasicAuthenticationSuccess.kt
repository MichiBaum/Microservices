package com.michibaum.authentication_service.database.basic_authentication

import jakarta.persistence.Column
import jakarta.persistence.DiscriminatorValue
import jakarta.persistence.Entity

@Entity
@DiscriminatorValue("success")
class BasicAuthenticationSuccess(
    @Column(name = "user_id", nullable = false)
    val userId: String,

    authenticationAttempt: BasicAuthenticationAttempt,
    username: String
) : BasicAuthenticationAttempt(
    authenticationAttempt = authenticationAttempt.authenticationAttempt,
    username = username
) {
    
    companion object{
        
        fun from(from: BasicAuthenticationAttempt, userId: String): BasicAuthenticationSuccess {
            return BasicAuthenticationSuccess(
                userId = userId,
                username = from.username,
                authenticationAttempt = from,
            )
        }
        
    }
    
}