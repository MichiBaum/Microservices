package com.michibaum.chess_service.app.person

import java.util.UUID

class PersonNotFoundException(id: UUID) : RuntimeException("Person with id '$id' not found")
