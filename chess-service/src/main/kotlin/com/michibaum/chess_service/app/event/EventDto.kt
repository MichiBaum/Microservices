package com.michibaum.chess_service.app.event

import com.michibaum.chess_service.app.eventcategory.EventCategoryDto
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerDto
import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.TimeControlCategory
import java.util.*

data class EventDto(
    val id: UUID,
    val title: String,
    val location: String?,
    val url: String? = null,
    val embedUrl: String? = null,
    val dateFrom: String,
    val dateTo: String,
    val internalComment: String = "",
    val eventMode: EventMode = EventMode.OTB,
    val organizer: EventOrganizerDto? = null,
    val platforms: List<ChessPlatform> = emptyList(),
    val timeControlCategories: List<TimeControlCategory> = emptyList(),
    val variants: List<GameVariant> = emptyList(),
    val categories: List<EventCategoryDto> = emptyList(),
)