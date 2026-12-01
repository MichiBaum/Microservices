package com.michibaum.chess_service.app.eventorganizer

import com.michibaum.chess_service.database.EventOrganizer
import org.springframework.stereotype.Component

@Component
class EventOrganizerConverter {

    fun toDto(organizer: EventOrganizer): EventOrganizerDto =
        EventOrganizerDto(
            id = organizer.idOrThrow(),
            name = organizer.name,
            url = organizer.url,
        )
}
