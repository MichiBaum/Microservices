package com.michibaum.admin_service.app.hosttech

sealed class HosttechException(
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

class MissingHosttechTokenException :
    HosttechException("No Hosttech API token is configured in memory for the current user.")

class InvalidHosttechTokenException(
    message: String,
    cause: Throwable? = null
) : HosttechException(message, cause)

class UpstreamHosttechException(
    message: String,
    val upstreamStatus: Int? = null,
    cause: Throwable? = null
) : HosttechException(message, cause)
