package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.TestcontainersConfiguration
import com.michibaum.chess_service.database.EventCategory
import com.michibaum.chess_service.database.EventCategoryRepository
import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.database.PersonRepository
import com.michibaum.chess_service.domain.EventProvider
import com.michibaum.chess_service.domain.PersonProvider
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.*

@AutoConfigureMockMvc
@SpringBootTest
@TestcontainersConfiguration
class PersonEventsIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var personRepository: PersonRepository

    @Autowired
    lateinit var eventRepository: EventRepository

    @Autowired
    lateinit var eventCategoryRepository: EventCategoryRepository

    @Test
    fun `return participated events with categories for person`() {
        // GIVEN
        val savedPerson = personRepository.save(PersonProvider.person())
        val otherPerson = personRepository.save(PersonProvider.person())
        val category = eventCategoryRepository.save(EventCategory(name = "World Championship", description = "Top tier"))
        val participatedEvent = eventRepository.save(
            EventProvider.event(
                title = "Participated Event",
                participants = mutableSetOf(savedPerson),
                categories = setOf(category)
            )
        )
        eventRepository.save(
            EventProvider.event(
                title = "Other Event",
                participants = mutableSetOf(otherPerson)
            )
        )

        // WHEN
        mockMvc.perform(
            get("/api/persons/${savedPerson.id}/events")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.length()").value(1),
            jsonPath("$[0].id").value(participatedEvent.id.toString()),
            jsonPath("$[0].title").value("Participated Event"),
            jsonPath("$[0].categories.length()").value(1),
            jsonPath("$[0].categories[0].title").value("World Championship")
        )
    }

    @Test
    fun `return empty list when person has no participated events`() {
        // GIVEN
        val savedPerson = personRepository.save(PersonProvider.person())

        // WHEN
        mockMvc.perform(
            get("/api/persons/${savedPerson.id}/events")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.length()").value(0)
        )
    }

    @Test
    fun `person events returns notFound if person id not found`() {
        // GIVEN
        val savedPerson = personRepository.save(PersonProvider.person())
        var uuid: UUID
        do {
            uuid = UUID.randomUUID()
        } while (savedPerson.id == uuid)

        // WHEN
        mockMvc.perform(
            get("/api/persons/$uuid/events")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isNotFound
        )
    }

    @Test
    fun `person events returns badRequest if person id malformed`() {
        // WHEN
        mockMvc.perform(
            get("/api/persons/abc/events")
                .with(user("user").authorities(SimpleGrantedAuthority("CHESS_SERVICE")))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isBadRequest
        )
    }
}
