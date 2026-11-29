package com.michibaum.chess_service.app.person

import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import java.time.format.DateTimeParseException

@RestControllerAdvice(assignableTypes = [PersonController::class])
class PersonExceptionHandler : ResponseEntityExceptionHandler() {

    private val log = LoggerFactory.getLogger(PersonExceptionHandler::class.java)

    @ExceptionHandler(PersonNotFoundException::class)
    fun handlePersonNotFound(ex: PersonNotFoundException): ResponseEntity<Void> {
        log.debug(ex.message)
        return ResponseEntity.notFound().build()
    }

    @ExceptionHandler(IllegalArgumentException::class, DateTimeParseException::class)
    fun handleBadRequest(ex: RuntimeException): ResponseEntity<Void> {
        log.debug("Invalid person request payload or parameter: {}", ex.message)
        return ResponseEntity.badRequest().build()
    }

    @ExceptionHandler(Exception::class)
    fun handleUnexpectedException(ex: Exception): ResponseEntity<Void> {
        if (ex is AccessDeniedException || ex is AuthenticationException) {
            throw ex
        }
        log.error("Unexpected error while handling person request", ex)
        return ResponseEntity.internalServerError().build()
    }
}
