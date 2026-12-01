package com.michibaum.chess_service.database

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.*

@Repository
interface EventRepository : JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {

    @EntityGraph(value = "with-details")
    @Query("SELECT DISTINCT e FROM Event e ORDER BY e.dateFrom DESC, e.title ASC")
    fun findAllEagerDetails(): List<Event>

    @EntityGraph(value = "with-details")
    fun findByDateToGreaterThanEqualAndDateFromLessThanEqualOrderByDateFromAscTitleAsc(
        recent: LocalDate,
        upcoming: LocalDate
    ): List<Event>

    @EntityGraph(value = "with-details")
    @Query("SELECT DISTINCT e FROM Event e WHERE e.id = :id")
    fun findByIdEagerDetails(id: UUID): Event?

    @EntityGraph(value = "with-details")
    @Query("SELECT DISTINCT e FROM Event e WHERE e.id IN :ids")
    fun findAllEagerDetailsByIdIn(ids: Collection<UUID>): List<Event>

    @EntityGraph(value = "with-participants-and-accounts")
    @Query("SELECT DISTINCT e FROM Event e WHERE e.id = :id")
    fun findByIdEagerParticipantsAndAccounts(id: UUID): Event?

    @EntityGraph(value = "with-details")
    @Query(
        value = """
            SELECT DISTINCT e FROM Event e
            JOIN e.participants participant
            WHERE participant.id = :personId
            ORDER BY e.dateFrom DESC, e.title ASC
        """
    )
    fun findByParticipantsIdEagerDetails(personId: UUID): List<Event>

    @Query("SELECT e.id FROM Event e ORDER BY e.id")
    fun findAllIds(): List<UUID>

    @Modifying
    @Query("UPDATE Event e SET e.organizer = null WHERE e.organizer = :organizer")
    fun nullifyOrganizer(organizer: EventOrganizer)
}