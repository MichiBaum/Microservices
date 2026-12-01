package com.michibaum.chess_service.app.eventorganizer

import com.michibaum.authentication_library.public_endpoints.PublicEndpoint
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
class EventOrganizerController(
    private val service: EventOrganizerService,
    private val converter: EventOrganizerConverter,
) {

    @PublicEndpoint
    @GetMapping("/api/event-organizers")
    fun getEventOrganizers(): ResponseEntity<List<EventOrganizerDto>> =
        ResponseEntity.ok(service.getAll().map(converter::toDto))

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @PostMapping("/api/event-organizers")
    fun createOrganizer(@Valid @RequestBody organizerDto: WriteEventOrganizerDto): ResponseEntity<EventOrganizerDto> {
        val created = service.create(organizerDto)
        return ResponseEntity(converter.toDto(created), HttpStatus.CREATED)
    }

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @PutMapping("/api/event-organizers/{id}")
    fun updateOrganizer(
        @PathVariable id: UUID,
        @Valid @RequestBody organizerDto: WriteEventOrganizerDto,
    ): ResponseEntity<EventOrganizerDto> {
        val updated = service.update(id, organizerDto)
        return ResponseEntity.ok(converter.toDto(updated))
    }

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @DeleteMapping("/api/event-organizers/{id}")
    fun deleteOrganizer(@PathVariable id: UUID): ResponseEntity<Void> {
        service.delete(id)
        return ResponseEntity.noContent().build()
    }
}
