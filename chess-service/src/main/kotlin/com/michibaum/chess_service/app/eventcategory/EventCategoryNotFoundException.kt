package com.michibaum.chess_service.app.eventcategory

import java.util.*

class EventCategoryNotFoundException(id: UUID) : RuntimeException("Event category not found: $id")
