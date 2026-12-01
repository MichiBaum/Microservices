package com.michibaum.chess_service.app.event

import com.michibaum.chess_service.TestcontainersConfiguration
import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.database.PersonRepository
import com.michibaum.chess_service.domain.EventProvider
import com.michibaum.chess_service.domain.PersonProvider
import org.hamcrest.Matchers.hasItems
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.ObjectMapper
import java.util.*

@AutoConfigureMockMvc
@SpringBootTest
@TestcontainersConfiguration
class EventControllerUpdateIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var eventRepository: EventRepository

    @Autowired
    lateinit var personRepository: PersonRepository

    @Autowired
    lateinit var objectMapper: ObjectMapper

    private fun adminUser() = user("admin").authorities(
        SimpleGrantedAuthority("CHESS_SERVICE"),
        SimpleGrantedAuthority("CHESS_SERVICE_ADMIN")
    )

    @Test
    fun `should update event when data is valid`() {
        val event = EventProvider.event(title = "Old Title")
        val savedEvent = eventRepository.save(event)

        val updateDto = WriteEventDto(
            title = "Updated Title",
            location = "Updated Location",
            dateFrom = "2026-06-01",
            dateTo = "2026-06-10",
            eventMode = EventMode.ONLINE,
            platforms = setOf(ChessPlatform.LICHESS),
        )

        mockMvc.perform(
            put("/api/events/${savedEvent.id}")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.id").value(savedEvent.id.toString()),
            jsonPath("$.title").value("Updated Title"),
            jsonPath("$.location").value("Updated Location"),
            jsonPath("$.eventMode").value("ONLINE"),
            jsonPath("$.platforms[0]").value("LICHESS"),
        )
    }

    @Test
    fun `should return forbidden when updating without CHESS_SERVICE_ADMIN`() {
        val savedEvent = eventRepository.save(EventProvider.event(title = "Protected Event"))
        val updateDto = WriteEventDto(
            title = "Attempted Update",
            location = "Zurich",
            dateFrom = "2026-06-01",
            dateTo = "2026-06-10",
        )

        mockMvc.perform(
            put("/api/events/${savedEvent.id}")
                .with(user("user").authorities(SimpleGrantedAuthority("CHESS_SERVICE")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isForbidden)
    }

    @Test
    fun `update returns notFound if event id not found`() {
        val uuid = UUID.randomUUID()
        val updateDto = WriteEventDto(
            title = "Updated Title",
            location = "Updated Location",
            dateFrom = "2026-06-01",
            dateTo = "2026-06-10",
        )

        mockMvc.perform(
            put("/api/events/$uuid")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isNotFound)
    }

    @Test
    fun `update returns badRequest if event id malformed`() {
        val updateDto = WriteEventDto(
            title = "Updated Title",
            location = "Updated Location",
            dateFrom = "2026-06-01",
            dateTo = "2026-06-10",
        )

        mockMvc.perform(
            put("/api/events/abc")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `update should return bad request when title is empty`() {
        val savedEvent = eventRepository.save(EventProvider.event(title = "Old Title"))
        val updateDto = WriteEventDto(
            title = "",
            location = "Updated Location",
            dateFrom = "2026-06-01",
            dateTo = "2026-06-10",
        )

        mockMvc.perform(
            put("/api/events/${savedEvent.id}")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `should update event by adding a participant`() {
        val person1 = personRepository.save(PersonProvider.person())
        val person2 = personRepository.save(PersonProvider.person())
        val savedEvent = eventRepository.save(EventProvider.event(participants = mutableSetOf(person1)))

        val updateDto = WriteEventDto(
            title = savedEvent.title,
            location = savedEvent.location,
            dateFrom = savedEvent.dateFrom.toString(),
            dateTo = savedEvent.dateTo.toString(),
            platforms = savedEvent.platforms,
            participantsIds = listOf(person1.id.toString(), person2.id.toString())
        )

        mockMvc.perform(
            put("/api/events/${savedEvent.id}")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isOk)

        mockMvc.perform(
            get("/api/events/${savedEvent.id}/participants")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.length()").value(2),
            jsonPath("$[*].id").value(hasItems(person1.id.toString(), person2.id.toString()))
        )
    }

    @Test
    fun `should update event by adding multiple participants`() {
        val person1 = personRepository.save(PersonProvider.person())
        val person2 = personRepository.save(PersonProvider.person())
        val person3 = personRepository.save(PersonProvider.person())
        val savedEvent = eventRepository.save(EventProvider.event(participants = mutableSetOf(person1)))

        val updateDto = WriteEventDto(
            title = savedEvent.title,
            location = savedEvent.location,
            dateFrom = savedEvent.dateFrom.toString(),
            dateTo = savedEvent.dateTo.toString(),
            platforms = savedEvent.platforms,
            participantsIds = listOf(person1.id.toString(), person2.id.toString(), person3.id.toString())
        )

        mockMvc.perform(
            put("/api/events/${savedEvent.id}")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isOk)

        mockMvc.perform(
            get("/api/events/${savedEvent.id}/participants")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.length()").value(3),
            jsonPath("$[*].id").value(hasItems(person1.id.toString(), person2.id.toString(), person3.id.toString()))
        )
    }

    @Test
    fun `should update event by removing a participant`() {
        val person1 = personRepository.save(PersonProvider.person())
        val person2 = personRepository.save(PersonProvider.person())
        val savedEvent = eventRepository.save(EventProvider.event(participants = mutableSetOf(person1, person2)))

        val updateDto = WriteEventDto(
            title = savedEvent.title,
            location = savedEvent.location,
            dateFrom = savedEvent.dateFrom.toString(),
            dateTo = savedEvent.dateTo.toString(),
            platforms = savedEvent.platforms,
            participantsIds = listOf(person1.id.toString())
        )

        mockMvc.perform(
            put("/api/events/${savedEvent.id}")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isOk)

        mockMvc.perform(
            get("/api/events/${savedEvent.id}/participants")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.length()").value(1),
            jsonPath("$[0].id").value(person1.id.toString())
        )
    }

    @Test
    fun `should update event by changing participants`() {
        val person1 = personRepository.save(PersonProvider.person())
        val person2 = personRepository.save(PersonProvider.person())
        val person3 = personRepository.save(PersonProvider.person())
        val savedEvent = eventRepository.save(EventProvider.event(participants = mutableSetOf(person1, person2)))

        val updateDto = WriteEventDto(
            title = savedEvent.title,
            location = savedEvent.location,
            dateFrom = savedEvent.dateFrom.toString(),
            dateTo = savedEvent.dateTo.toString(),
            platforms = savedEvent.platforms,
            participantsIds = listOf(person2.id.toString(), person3.id.toString())
        )

        mockMvc.perform(
            put("/api/events/${savedEvent.id}")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isOk)

        mockMvc.perform(
            get("/api/events/${savedEvent.id}/participants")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.length()").value(2),
            jsonPath("$[*].id").value(hasItems(person2.id.toString(), person3.id.toString()))
        )
    }
}
