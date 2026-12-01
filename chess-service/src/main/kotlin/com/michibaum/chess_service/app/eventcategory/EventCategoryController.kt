package com.michibaum.chess_service.app.eventcategory

import com.michibaum.authentication_library.public_endpoints.PublicEndpoint
import com.michibaum.chess_service.app.event.EventConverter
import com.michibaum.chess_service.app.event.EventService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
class EventCategoryController(
    private val service: EventCategoryService,
    private val converter: EventCategoryConverter,
    private val eventService: EventService,
    private val eventConverter: EventConverter,
) {

    @PublicEndpoint
    @GetMapping("/api/event-categories")
    fun getEventCategories(): ResponseEntity<List<EventCategoryDto>> {
        val categoryDtos = service.getAll()
            .map(converter::toDto)
        return ResponseEntity.ok(categoryDtos)
    }

    @PublicEndpoint
    @Transactional(propagation = Propagation.REQUIRED, readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @GetMapping("/api/event-categories/with-events")
    fun getEventCategoriesWithEvents(): ResponseEntity<List<EventCategoryWithEventDto>> {
        val categories = service.getAll()
        val events = eventService.findAllEagerDetails()
        val result = eventConverter.toCategoriesWithEventsDto(categories, events)
        return ResponseEntity.ok(result)
    }

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @PostMapping("/api/event-categories")
    fun createCategory(@Valid @RequestBody categoryDto: WriteEventCategoryDto): ResponseEntity<EventCategoryDto> {
        val category = service.create(categoryDto)
        return ResponseEntity(converter.toDto(category), HttpStatus.CREATED)
    }

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @PutMapping("/api/event-categories/{id}")
    fun updateCategory(
        @PathVariable id: UUID,
        @Valid @RequestBody categoryDto: WriteEventCategoryDto,
    ): ResponseEntity<EventCategoryDto> {
        val updated = service.updateById(id, categoryDto)
        return ResponseEntity.ok(converter.toDto(updated))
    }

    @PreAuthorize("hasAuthority('CHESS_SERVICE_ADMIN')")
    @DeleteMapping("/api/event-categories/{id}")
    fun deleteCategory(@PathVariable id: UUID): ResponseEntity<Void> {
        service.delete(id)
        return ResponseEntity.noContent().build()
    }
}