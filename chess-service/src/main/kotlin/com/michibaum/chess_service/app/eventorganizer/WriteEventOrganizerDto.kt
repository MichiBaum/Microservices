package com.michibaum.chess_service.app.eventorganizer

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class WriteEventOrganizerDto(
    @field:NotBlank
    @field:Size(max = 255)
    val name: String,

    @field:Size(max = 255)
    @field:Pattern(regexp = "^$|^https?://.+$", message = "URL must start with http:// or https://")
    val url: String? = null,
)
