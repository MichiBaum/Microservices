package com.michibaum.chess_service.app.eventorganizer

import java.util.*

data class EventOrganizerDto(
    val id: UUID,
    val name: String,
    val url: String? = null,
)
