package com.michibaum.authentication_service.database

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(name = "refresh_token")
class RefreshTokenEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID,

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    val tokenHash: String,

    @Column(name = "family_id", nullable = false)
    val familyId: UUID,

    @Column(name = "user_id", nullable = false)
    val userId: String,

    @Column(name = "username", nullable = false)
    val username: String,

    @Column(name = "issued_at_ms", nullable = false)
    val issuedAtMillis: Long,

    @Column(name = "expires_at", nullable = false)
    val expiresAt: LocalDateTime,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime,

    @Column(name = "revoked_at")
    var revokedAt: LocalDateTime? = null,

    @Column(name = "replaced_by_id")
    var replacedById: UUID? = null
)
