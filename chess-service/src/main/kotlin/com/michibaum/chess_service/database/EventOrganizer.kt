package com.michibaum.chess_service.database

import jakarta.persistence.*
import java.util.*

@Entity
@Table(name = "event_organizer")
class EventOrganizer(
    @Column(nullable = false, unique = true)
    val name: String,

    @Column(nullable = true)
    val url: String? = null,

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
) {
    fun idOrThrow(): UUID = id ?: throw IdNullException()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EventOrganizer) return false
        return id != null && id == other.id
    }

    override fun hashCode(): Int = javaClass.hashCode()
}
