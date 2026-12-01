package com.michibaum.chess_service.app.event

import com.michibaum.authentication_library.Security
import com.michibaum.authentication_library.anyOf
import com.michibaum.chess_service.app.eventcategory.EventCategoryConverter
import com.michibaum.chess_service.app.eventcategory.EventCategoryWithEventDto
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerConverter
import com.michibaum.chess_service.database.Event
import com.michibaum.chess_service.database.EventCategory
import com.michibaum.permission_library.Permissions
import org.springframework.stereotype.Component
import java.util.*

@Component
class EventConverter(
    private val eventCategoryConverter: EventCategoryConverter,
    private val eventOrganizerConverter: EventOrganizerConverter,
) {

    fun toDto(event: Event): EventDto {
        return EventDto(
            id = event.idOrThrow(),
            title = event.title,
            location = event.location,
            url = event.url,
            embedUrl = event.embedUrl,
            dateFrom = event.dateFrom.toString(),
            dateTo = event.dateTo.toString(),
            internalComment = getInternalComment(event.internalComment),
            eventMode = event.eventMode,
            organizer = event.organizer?.let(eventOrganizerConverter::toDto),
            platforms = event.platforms.sortedBy { it.ordinal },
            timeControlCategories = event.timeControlCategories.sortedBy { it.ordinal },
            variants = event.variants.sortedBy { it.ordinal },
            categories = event.categories.sortedBy { it.name }.map(eventCategoryConverter::toDto),
        )
    }

    private fun getInternalComment(comment: String): String {
        val authentication = Security.authentication
        return if (authentication != null && authentication.anyOf(Permissions.CHESS_SERVICE_ADMIN)) comment else ""
    }

    fun toCategoriesWithEventsDto(
        categories: List<EventCategory>,
        events: List<Event>,
    ): List<EventCategoryWithEventDto> {
        val eventsByCategoryId = HashMap<UUID, MutableList<EventDto>>()
        for (event in events) {
            val eventDto = toDto(event)
            for (category in event.categories) {
                val categoryId = category.idOrThrow()
                eventsByCategoryId.getOrPut(categoryId) { mutableListOf() }.add(eventDto)
            }
        }

        return categories.map { category ->
            val categoryEvents = eventsByCategoryId[category.idOrThrow()] ?: emptyList()
            eventCategoryConverter.toDto(category, categoryEvents)
        }
    }
}