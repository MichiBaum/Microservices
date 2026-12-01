package com.michibaum.chess_service.domain

import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.Event
import com.michibaum.chess_service.database.EventCategory
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.EventOrganizer
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.Person
import com.michibaum.chess_service.database.TimeControlCategory
import java.time.LocalDate

class EventProvider {

    companion object {

        fun event(
            title: String = "2024 FIDE World Championship",
            location: String? = "Zürich",
            url: String? = "https://www.chess.com/events/2024-fide-chess-world-championship",
            embedUrl: String? = "https://www.chess.com/events/embed/2024-fide-chess-world-championship",
            dateFrom: LocalDate = LocalDate.now().minusWeeks(2),
            dateTo: LocalDate = LocalDate.now().minusWeeks(1),
            eventMode: EventMode = EventMode.OTB,
            organizer: EventOrganizer? = null,
            platforms: Set<ChessPlatform> = setOf(ChessPlatform.FIDE),
            timeControlCategories: Set<TimeControlCategory> = setOf(TimeControlCategory.CLASSICAL),
            variants: Set<GameVariant> = setOf(GameVariant.STANDARD),
            participants: MutableSet<Person> = mutableSetOf(),
            categories: Set<EventCategory> = setOf(),
        ): Event =
            Event(
                title = title,
                location = location,
                url = url,
                embedUrl = embedUrl,
                dateFrom = dateFrom,
                dateTo = dateTo,
                internalComment = "",
                eventMode = eventMode,
                organizer = organizer,
                platforms = platforms,
                timeControlCategories = timeControlCategories,
                variants = variants,
                participants = participants,
                categories = categories,
            )
    }
}