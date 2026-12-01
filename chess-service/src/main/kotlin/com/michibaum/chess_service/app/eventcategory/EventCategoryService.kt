package com.michibaum.chess_service.app.eventcategory

import com.michibaum.chess_service.database.EventCategory
import com.michibaum.chess_service.database.EventCategoryRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.*
import kotlin.jvm.optionals.getOrNull

@Service
class EventCategoryService(
    private val eventCategoryRepository: EventCategoryRepository,
) {

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun getAll(): List<EventCategory> =
        eventCategoryRepository.findAllByOrderByNameAsc()

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun findAllById(categoryIds: List<UUID>): List<EventCategory> =
        eventCategoryRepository.findAllById(categoryIds)

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun find(id: UUID): EventCategory? =
        eventCategoryRepository.findById(id).getOrNull()

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun create(categoryDto: WriteEventCategoryDto): EventCategory {
        val category = EventCategory(
            name = categoryDto.title.trim(),
            description = categoryDto.description.trim(),
        )
        return eventCategoryRepository.save(category)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun update(category: EventCategory, categoryDto: WriteEventCategoryDto): EventCategory {
        val newCategory = EventCategory(
            name = categoryDto.title.trim(),
            description = categoryDto.description.trim(),
            id = category.id,
        )
        return eventCategoryRepository.save(newCategory)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun updateById(id: UUID, categoryDto: WriteEventCategoryDto): EventCategory {
        val category = find(id) ?: throw EventCategoryNotFoundException(id)
        return update(category, categoryDto)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun delete(id: UUID) {
        val category = find(id) ?: throw EventCategoryNotFoundException(id)
        val categoryId = category.idOrThrow()
        eventCategoryRepository.deleteEventMappings(categoryId)
        eventCategoryRepository.delete(category)
    }
}