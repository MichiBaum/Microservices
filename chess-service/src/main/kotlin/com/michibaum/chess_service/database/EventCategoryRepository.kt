package com.michibaum.chess_service.database

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface EventCategoryRepository : JpaRepository<EventCategory, UUID> {

    fun findAllByOrderByNameAsc(): List<EventCategory>

    @Modifying
    @Query(value = "DELETE FROM event_category_mapping WHERE category_id = :categoryId", nativeQuery = true)
    fun deleteEventMappings(categoryId: UUID)
}