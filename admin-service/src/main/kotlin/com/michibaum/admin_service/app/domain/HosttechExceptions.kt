package com.michibaum.admin_service.app.domain

class MissingHosttechTokenException :
    RuntimeException("No Hosttech API token is configured in memory for the current user.")

class InvalidHosttechTokenException(message: String) :
    RuntimeException(message)

class UpstreamHosttechException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)
