package com.michibaum.chess_service.app.eventorganizer

import java.util.*

class EventOrganizerNotFoundException(id: UUID) : RuntimeException("Event organizer not found: $id")

class EventOrganizerConflictException(name: String) : RuntimeException("Event organizer already exists: $name")
