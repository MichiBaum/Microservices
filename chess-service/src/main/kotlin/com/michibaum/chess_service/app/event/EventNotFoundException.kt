package com.michibaum.chess_service.app.event

import java.util.*

class EventNotFoundException(id: UUID) : RuntimeException("Event not found: $id")
