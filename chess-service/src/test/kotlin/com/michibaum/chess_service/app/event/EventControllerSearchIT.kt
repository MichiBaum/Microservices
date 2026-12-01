package com.michibaum.chess_service.app.event

import com.michibaum.chess_service.TestcontainersConfiguration
import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.EventCategory
import com.michibaum.chess_service.database.EventCategoryRepository
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.EventOrganizer
import com.michibaum.chess_service.database.EventOrganizerRepository
import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.TimeControlCategory
import com.michibaum.chess_service.domain.EventProvider
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@AutoConfigureMockMvc
@SpringBootTest
@TestcontainersConfiguration
class EventControllerSearchIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var eventRepository: EventRepository

    @Autowired
    lateinit var eventCategoryRepository: EventCategoryRepository

    @Autowired
    lateinit var eventOrganizerRepository: EventOrganizerRepository

    @Test
    fun `should search events publicly by partial case-insensitive title`() {
        eventRepository.save(EventProvider.event(title = "Unique Searchable Championship 2026"))

        mockMvc.perform(
            get("/api/events/search")
                .param("title", "searchable championship")
                .param("pageNumber", "0")
                .param("pageSize", "10")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$[0].title").value("Unique Searchable Championship 2026")
        )
    }

    @Test
    fun `should search events by partial case-insensitive location`() {
        eventRepository.save(EventProvider.event(location = "Reykjavik Harpa Hall"))

        mockMvc.perform(
            get("/api/events/search")
                .param("location", "harpa")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$[0].location").value("Reykjavik Harpa Hall")
        )
    }

    @Test
    fun `should search events by category without LazyInitializationException`() {
        val savedCategory = eventCategoryRepository.save(
            EventCategory(name = "Unique Searchable Category", description = "Description")
        )
        eventRepository.save(EventProvider.event(title = "Category Event", categories = setOf(savedCategory)))

        mockMvc.perform(
            get("/api/events/search")
                .param("category", "searchable category")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$[0].title").value("Category Event"),
            jsonPath("$[0].categories[0].title").value("Unique Searchable Category"),
        )
    }

    @Test
    fun `should filter events by organizer, mode, platform, time control, variant, and url presence`() {
        val organizer = eventOrganizerRepository.save(
            EventOrganizer(name = "Titled Tuesday Org", url = "https://www.chess.com")
        )
        eventRepository.save(
            EventProvider.event(
                title = "Spring Chess960 Blitz Arena",
                location = null,
                url = "https://www.chess.com/tournament/spring-960",
                embedUrl = null,
                eventMode = EventMode.ONLINE,
                organizer = organizer,
                platforms = setOf(ChessPlatform.CHESSCOM),
                timeControlCategories = setOf(TimeControlCategory.BLITZ),
                variants = setOf(GameVariant.CHESS960),
            )
        )

        mockMvc.perform(
            get("/api/events/search")
                .param("organizer", "titled tuesday")
                .param("eventMode", "ONLINE")
                .param("platform", "CHESSCOM")
                .param("timeControlCategory", "BLITZ")
                .param("variant", "CHESS960")
                .param("url", "true")
                .param("embedUrl", "false")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.length()").value(1),
            jsonPath("$[0].title").value("Spring Chess960 Blitz Arena"),
            jsonPath("$[0].eventMode").value("ONLINE"),
            jsonPath("$[0].organizer.name").value("Titled Tuesday Org"),
        )
    }
}
