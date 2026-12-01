package com.michibaum.chess_service.app.eventorganizer

import com.michibaum.chess_service.TestcontainersConfiguration
import com.michibaum.chess_service.database.EventOrganizerRepository
import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.domain.EventProvider
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.nullValue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.ObjectMapper

@AutoConfigureMockMvc
@SpringBootTest
@TestcontainersConfiguration
class EventOrganizerControllerIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var organizerRepository: EventOrganizerRepository

    @Autowired
    lateinit var eventRepository: EventRepository

    @Autowired
    lateinit var objectMapper: ObjectMapper

    private fun adminUser() = user("admin").authorities(
        SimpleGrantedAuthority("CHESS_SERVICE"),
        SimpleGrantedAuthority("CHESS_SERVICE_ADMIN")
    )

    @Test
    fun `should create, list, update, and delete organizer while nullifying linked events`() {
        val createDto = WriteEventOrganizerDto(
            name = "Biel International Chess Festival",
            url = "https://www.bielchessfestival.ch",
        )

        val createRes = mockMvc.perform(
            post("/api/event-organizers")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isCreated,
            jsonPath("$.name").value("Biel International Chess Festival"),
            jsonPath("$.url").value("https://www.bielchessfestival.ch"),
        ).andReturn()

        val organizerId = objectMapper.readTree(createRes.response.contentAsString).get("id").asText()
        val organizerEntity = organizerRepository.findById(java.util.UUID.fromString(organizerId)).orElseThrow()

        // Duplicate name returns 409 Conflict
        mockMvc.perform(
            post("/api/event-organizers")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isConflict)

        // Link an event to this organizer
        val savedEvent = eventRepository.save(
            EventProvider.event(title = "Biel Masters 2026", organizer = organizerEntity)
        )

        // Public GET lists organizers
        mockMvc.perform(
            get("/api/event-organizers").accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isOk)

        // Update organizer
        val updateDto = WriteEventOrganizerDto(
            name = "Biel Chess Festival",
            url = "https://bielchessfestival.ch",
        )
        mockMvc.perform(
            put("/api/event-organizers/$organizerId")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.name").value("Biel Chess Festival"),
        )

        // Delete organizer -> event remains intact with organizer == null
        mockMvc.perform(
            delete("/api/event-organizers/$organizerId")
                .with(adminUser())
        ).andExpect(status().isNoContent)

        assertThat(eventRepository.existsById(savedEvent.id!!)).isTrue()
        mockMvc.perform(
            get("/api/events/${savedEvent.id}").accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.organizer").value(nullValue())
        )
    }

    @Test
    fun `should forbid non-admin user from creating organizer`() {
        val createDto = WriteEventOrganizerDto(name = "Non-Admin Org")

        mockMvc.perform(
            post("/api/event-organizers")
                .with(user("user").authorities(SimpleGrantedAuthority("CHESS_SERVICE")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createDto))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isForbidden)
    }
}
