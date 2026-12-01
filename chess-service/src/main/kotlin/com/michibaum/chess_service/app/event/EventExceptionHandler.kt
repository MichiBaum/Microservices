package com.michibaum.chess_service.app.event

import com.michibaum.chess_service.app.eventcategory.EventCategoryController
import com.michibaum.chess_service.app.eventcategory.EventCategoryNotFoundException
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerConflictException
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerController
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerNotFoundException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import java.time.format.DateTimeParseException

@RestControllerAdvice(
    assignableTypes = [
        EventController::class,
        EventCategoryController::class,
        EventOrganizerController::class,
    ]
)
class EventExceptionHandler : ResponseEntityExceptionHandler() {

    private val log = LoggerFactory.getLogger(EventExceptionHandler::class.java)

    @ExceptionHandler(
        EventNotFoundException::class,
        EventCategoryNotFoundException::class,
        EventOrganizerNotFoundException::class,
    )
    fun handleNotFound(ex: RuntimeException): ResponseEntity<Void> {
        log.debug(ex.message)
        return ResponseEntity.notFound().build()
    }

    @ExceptionHandler(EventOrganizerConflictException::class)
    fun handleConflict(ex: EventOrganizerConflictException): ResponseEntity<Void> {
        log.debug(ex.message)
        return ResponseEntity.status(HttpStatus.CONFLICT).build()
    }

    @ExceptionHandler(IllegalArgumentException::class, DateTimeParseException::class)
    fun handleBadRequest(ex: RuntimeException): ResponseEntity<Void> {
        log.debug("Invalid event request payload or parameter: {}", ex.message)
        return ResponseEntity.badRequest().build()
    }

    @ExceptionHandler(Exception::class)
    fun handleUnexpectedException(ex: Exception): ResponseEntity<Void> {
        if (ex is AccessDeniedException || ex is AuthenticationException) {
            throw ex
        }
        log.error("Unexpected error while handling event request", ex)
        return ResponseEntity.internalServerError().build()
    }
}
