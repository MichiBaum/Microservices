package com.michibaum.chess_service.app.eventorganizer

import com.michibaum.chess_service.database.EventOrganizer
import com.michibaum.chess_service.database.EventOrganizerRepository
import com.michibaum.chess_service.database.EventRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.*
import kotlin.jvm.optionals.getOrNull

@Service
class EventOrganizerService(
    private val eventOrganizerRepository: EventOrganizerRepository,
    private val eventRepository: EventRepository,
) {

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun getAll(): List<EventOrganizer> =
        eventOrganizerRepository.findAllByOrderByNameAsc()

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun find(id: UUID): EventOrganizer? =
        eventOrganizerRepository.findById(id).getOrNull()

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun create(dto: WriteEventOrganizerDto): EventOrganizer {
        val normalizedName = dto.name.trim()
        if (eventOrganizerRepository.existsByNameIgnoreCase(normalizedName)) {
            throw EventOrganizerConflictException(normalizedName)
        }
        val organizer = EventOrganizer(
            name = normalizedName,
            url = dto.url?.trim()?.takeIf { it.isNotEmpty() },
        )
        return eventOrganizerRepository.save(organizer)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun update(id: UUID, dto: WriteEventOrganizerDto): EventOrganizer {
        val existing = find(id) ?: throw EventOrganizerNotFoundException(id)
        val normalizedName = dto.name.trim()
        if (eventOrganizerRepository.existsByNameIgnoreCaseAndIdNot(normalizedName, id)) {
            throw EventOrganizerConflictException(normalizedName)
        }
        val updated = EventOrganizer(
            name = normalizedName,
            url = dto.url?.trim()?.takeIf { it.isNotEmpty() },
            id = existing.id,
        )
        return eventOrganizerRepository.save(updated)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun delete(id: UUID) {
        val organizer = find(id) ?: throw EventOrganizerNotFoundException(id)
        eventRepository.nullifyOrganizer(organizer)
        eventOrganizerRepository.delete(organizer)
    }
}
