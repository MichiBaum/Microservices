package com.michibaum.chess_service.app.eventcategory

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class WriteEventCategoryDto(
    @field:NotBlank
    @field:Size(max = 255)
    val title: String,
    @field:NotBlank
    @field:Size(max = 255)
    val description: String,
)