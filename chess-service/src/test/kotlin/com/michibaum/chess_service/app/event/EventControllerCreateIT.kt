package com.michibaum.chess_service.app.event

import com.michibaum.chess_service.TestcontainersConfiguration
import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.EventOrganizer
import com.michibaum.chess_service.database.EventOrganizerRepository
import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.PersonRepository
import com.michibaum.chess_service.database.TimeControlCategory
import com.michibaum.chess_service.domain.PersonProvider
import org.hamcrest.Matchers.containsInAnyOrder
import org.hamcrest.Matchers.hasItems
import org.hamcrest.Matchers.nullValue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.ObjectMapper

@AutoConfigureMockMvc
@SpringBootTest
@TestcontainersConfiguration
class EventControllerCreateIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var eventRepository: EventRepository

    @Autowired
    lateinit var eventOrganizerRepository: EventOrganizerRepository

    @Autowired
    lateinit var personRepository: PersonRepository

    @Autowired
    lateinit var objectMapper: ObjectMapper

    private fun adminUser() = user("admin").authorities(
        SimpleGrantedAuthority("CHESS_SERVICE"),
        SimpleGrantedAuthority("CHESS_SERVICE_ADMIN")
    )

    @Test
    fun `should create real-life OTB event without organizer or platform`() {
        val eventDto = WriteEventDto(
            title = "Zürich Club Open",
            location = "Zürich",
            dateFrom = "2026-05-01",
            dateTo = "2026-05-10",
            eventMode = EventMode.OTB,
            organizerId = null,
            platforms = emptySet(),
            timeControlCategories = setOf(TimeControlCategory.CLASSICAL),
            variants = setOf(GameVariant.STANDARD),
        )

        mockMvc.perform(
            post("/api/events")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isCreated,
            jsonPath("$.id").exists(),
            jsonPath("$.title").value("Zürich Club Open"),
            jsonPath("$.location").value("Zürich"),
            jsonPath("$.dateFrom").value("2026-05-01"),
            jsonPath("$.dateTo").value("2026-05-10"),
            jsonPath("$.eventMode").value("OTB"),
            jsonPath("$.organizer").value(nullValue()),
            jsonPath("$.platforms.length()").value(0),
            jsonPath("$.timeControlCategories[0]").value("CLASSICAL"),
            jsonPath("$.variants[0]").value("STANDARD"),
        )
    }

    @Test
    fun `should create event with organizer and multiple platforms`() {
        val organizer = eventOrganizerRepository.save(
            EventOrganizer(name = "Freestyle Chess", url = "https://www.freestyle-chess.com")
        )
        val eventDto = WriteEventDto(
            title = "Weissenhaus Freestyle Grand Slam",
            location = "Wangels",
            dateFrom = "2026-02-07",
            dateTo = "2026-02-14",
            eventMode = EventMode.HYBRID,
            organizerId = organizer.id.toString(),
            platforms = setOf(ChessPlatform.FREESTYLE, ChessPlatform.CHESSCOM),
            timeControlCategories = setOf(TimeControlCategory.RAPID, TimeControlCategory.CLASSICAL),
            variants = setOf(GameVariant.CHESS960),
        )

        mockMvc.perform(
            post("/api/events")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isCreated,
            jsonPath("$.eventMode").value("HYBRID"),
            jsonPath("$.organizer.id").value(organizer.id.toString()),
            jsonPath("$.organizer.name").value("Freestyle Chess"),
            jsonPath("$.platforms").value(containsInAnyOrder("CHESSCOM", "FREESTYLE")),
            jsonPath("$.timeControlCategories").value(containsInAnyOrder("RAPID", "CLASSICAL")),
            jsonPath("$.variants[0]").value("CHESS960"),
        )
    }

    @Test
    fun `should return forbidden when user lacks CHESS_SERVICE_ADMIN`() {
        val eventDto = WriteEventDto(
            title = "Unauthorized Event",
            location = "London",
            dateFrom = "2026-05-01",
            dateTo = "2026-05-10",
        )

        mockMvc.perform(
            post("/api/events")
                .with(user("user").authorities(SimpleGrantedAuthority("CHESS_SERVICE")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isForbidden)
    }

    @Test
    fun `should return bad request when title is empty`() {
        val eventDto = WriteEventDto(
            title = "",
            location = "London",
            dateFrom = "2026-05-01",
            dateTo = "2026-05-10",
        )

        mockMvc.perform(
            post("/api/events")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `should return bad request when date format is invalid`() {
        val eventDto = WriteEventDto(
            title = "Invalid Date Event",
            location = "London",
            dateFrom = "01-05-2026",
            dateTo = "2026-05-10",
        )

        mockMvc.perform(
            post("/api/events")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `should return bad request when calendar date is impossible`() {
        val eventDto = WriteEventDto(
            title = "Impossible Calendar Date Event",
            location = "London",
            dateFrom = "2026-02-31",
            dateTo = "2026-03-05",
        )

        mockMvc.perform(
            post("/api/events")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `should return bad request when dateTo is before dateFrom`() {
        val eventDto = WriteEventDto(
            title = "Inverted Range Event",
            location = "London",
            dateFrom = "2026-05-10",
            dateTo = "2026-05-01",
        )

        mockMvc.perform(
            post("/api/events")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `should save internal comment for admin and hide it from public readers`() {
        val eventDto = WriteEventDto(
            title = "Admin Event",
            location = "London",
            dateFrom = "2026-05-01",
            dateTo = "2026-05-10",
            internalComment = "Secret comment",
        )

        val result = mockMvc.perform(
            post("/api/events")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isCreated,
            jsonPath("$.internalComment").value("Secret comment")
        ).andReturn()

        val createdId = objectMapper.readTree(result.response.contentAsString).get("id").asText()

        mockMvc.perform(
            get("/api/events/$createdId")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.internalComment").value("")
        )
    }

    @Test
    fun `should create event with participants`() {
        val person1 = personRepository.save(PersonProvider.person())
        val person2 = personRepository.save(PersonProvider.person())

        val eventDto = WriteEventDto(
            title = "Event with participants",
            location = "Zurich",
            dateFrom = "2026-06-01",
            dateTo = "2026-06-10",
            participantsIds = listOf(person1.id.toString(), person2.id.toString())
        )

        val result = mockMvc.perform(
            post("/api/events")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(eventDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isCreated)
            .andReturn()

        val createdEventId = objectMapper.readTree(result.response.contentAsString).get("id").asText()

        mockMvc.perform(
            get("/api/events/$createdEventId/participants")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.length()").value(2),
            jsonPath("$[*].id").value(hasItems(person1.id.toString(), person2.id.toString()))
        )
    }
}
