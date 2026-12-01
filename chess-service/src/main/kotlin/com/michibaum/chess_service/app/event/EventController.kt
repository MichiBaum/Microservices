package com.michibaum.chess_service.app.event

import com.michibaum.authentication_library.public_endpoints.PublicEndpoint
import com.michibaum.authentication_library.public_endpoints.PublicPattern
import com.michibaum.chess_service.app.game.GameConverter
import com.michibaum.chess_service.app.game.GameResponseDto
import com.michibaum.chess_service.app.game.GameService
import com.michibaum.chess_service.app.person.PersonConverter
import com.michibaum.chess_service.app.person.PersonDto
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.*
import java.time.LocalDate
import java.util.*

@RestController
class EventController(
    private val eventService: EventService,
    private val eventConverter: EventConverter,
    private val personConverter: PersonConverter,
    private val gameService: GameService,
    private val gameConverter: GameConverter,
) {

    @PublicEndpoint
    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    @GetMapping("/api/events")
    fun getAllEvents(): List<EventDto> =
        eventService.findAllEagerDetails()
            .map(eventConverter::toDto)

    @PublicEndpoint
    @Transactional(propagation = Propagation.REQUIRED, readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @GetMapping("/api/events/search")
    fun searchEvents(@ModelAttribute param: SearchEventDto): List<EventDto> =
        eventService.search(param)
            .map(eventConverter::toDto)

    @PublicEndpoint
    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    @GetMapping("/api/events/recent-upcoming")
    fun getAllRecentAndUpcomingEvents(): List<EventDto> {
        val now = LocalDate.now()
        val recent = now.minusMonths(1)
        val upcoming = now.plusMonths(2)
        return eventService.findRecentAndUpcoming(recent, upcoming)
            .map(eventConverter::toDto)
    }

    @PublicEndpoint(PublicPattern.UUID)
    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    @GetMapping("/api/events/{id}")
    fun getEvent(@PathVariable id: UUID): ResponseEntity<EventDto> {
        val event = eventService.findEagerDetails(id) ?: throw EventNotFoundException(id)
        return ResponseEntity.ok(eventConverter.toDto(event))
    }

    @PublicEndpoint(PublicPattern.UUID)
    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    @GetMapping("/api/events/{id}/participants")
    fun getEventParticipants(@PathVariable id: UUID): ResponseEntity<List<PersonDto>> {
        val event = eventService.findEagerParticipants(id) ?: throw EventNotFoundException(id)
        val participants = event.participants
            .sortedWith(compareBy({ it.lastname }, { it.firstname }))
            .map(personConverter::convert)
        return ResponseEntity.ok(participants)
    }

    @PublicEndpoint(PublicPattern.UUID)
    @Transactional(propagation = Propagation.REQUIRED, readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @GetMapping("/api/events/{id}/games")
    fun getEventGames(@PathVariable id: UUID): ResponseEntity<List<GameResponseDto>> {
        val event = eventService.find(id) ?: throw EventNotFoundException(id)
        val games = gameService.getByEvent(event)
        return ResponseEntity.ok(games.map(gameConverter::convert))
    }

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    @PostMapping("/api/events")
    fun createEvent(@Valid @RequestBody eventDto: WriteEventDto): ResponseEntity<EventDto> {
        val event = eventService.create(eventDto)
        return ResponseEntity(eventConverter.toDto(event), HttpStatus.CREATED)
    }

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    @PutMapping("/api/events/{id}")
    fun updateEvent(
        @PathVariable id: UUID,
        @Valid @RequestBody eventDto: WriteEventDto,
    ): ResponseEntity<EventDto> {
        val updated = eventService.updateById(id, eventDto)
        return ResponseEntity.ok(eventConverter.toDto(updated))
    }

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @DeleteMapping("/api/events/{id}")
    fun deleteEvent(@PathVariable id: UUID): ResponseEntity<Void> {
        eventService.deleteById(id)
        return ResponseEntity.noContent().build()
    }
}