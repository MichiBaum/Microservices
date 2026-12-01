package com.michibaum.chess_service.app.event

import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.TimeControlCategory
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class WriteEventDto(
    @field:NotBlank
    @field:Size(max = 255)
    val title: String,

    @field:Size(max = 255)
    val location: String? = null,

    @field:NotBlank
    @field:Pattern(regexp = "^\\d{4}-(0[1-9]|1[012])-(0[1-9]|[12][0-9]|3[01])\$")
    val dateFrom: String,

    @field:NotBlank
    @field:Pattern(regexp = "^\\d{4}-(0[1-9]|1[012])-(0[1-9]|[12][0-9]|3[01])\$")
    val dateTo: String,

    @field:Size(max = 255)
    @field:Pattern(regexp = "^$|^https?://.+$", message = "URL must start with http:// or https://")
    val url: String? = null,

    @field:Size(max = 255)
    @field:Pattern(regexp = "^$|^https?://.+$", message = "Embed URL must start with http:// or https://")
    val embedUrl: String? = null,

    val internalComment: String? = "",

    val eventMode: EventMode = EventMode.OTB,

    val organizerId: String? = null,

    val platforms: Set<ChessPlatform> = emptySet(),

    val timeControlCategories: Set<TimeControlCategory> = emptySet(),

    val variants: Set<GameVariant> = setOf(GameVariant.STANDARD),

    val categoryIds: List<String> = emptyList(),

    val participantsIds: List<String> = emptyList(),
)
