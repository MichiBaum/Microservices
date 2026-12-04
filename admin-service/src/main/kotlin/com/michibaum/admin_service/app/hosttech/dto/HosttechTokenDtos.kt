package com.michibaum.admin_service.app.hosttech.dto

import jakarta.validation.constraints.NotBlank

data class SaveHosttechTokenRequestDto(
    @field:NotBlank
    val token: String
) {
    override fun toString(): String = "SaveHosttechTokenRequestDto(token=[REDACTED])"
}

data class HosttechTokenStatusDto(
    val configured: Boolean
)

data class HosttechErrorResponseDto(
    val code: String,
    val message: String
)

data class AcmeCleanupResultDto(
    val scannedZones: Int,
    val deletedRecords: Int,
    val failedZones: List<String> = emptyList()
)
