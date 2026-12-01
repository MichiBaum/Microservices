package com.michibaum.chess_service.app.eventcategory

import com.michibaum.chess_service.TestcontainersConfiguration
import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.domain.EventProvider
import org.assertj.core.api.Assertions.assertThat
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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.ObjectMapper
import java.util.*

@AutoConfigureMockMvc
@SpringBootTest
@TestcontainersConfiguration
class EventCategoryControllerIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var categoryService: EventCategoryService

    @Autowired
    lateinit var eventRepository: EventRepository

    @Autowired
    lateinit var objectMapper: ObjectMapper

    private fun adminUser() = user("admin").authorities(
        SimpleGrantedAuthority("CHESS_SERVICE"),
        SimpleGrantedAuthority("CHESS_SERVICE_ADMIN")
    )

    @Test
    fun `with-events includes empty categories and deleting category preserves linked events`() {
        val createEmptyCat = WriteEventCategoryDto(title = "Empty Category Z", description = "No events yet")
        val emptyCatRes = mockMvc.perform(
            post("/api/event-categories")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createEmptyCat))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isCreated).andReturn()
        val emptyCatId = objectMapper.readTree(emptyCatRes.response.contentAsString).get("id").asText()

        val createPopulatedCat = WriteEventCategoryDto(title = "Populated Category A", description = "Has events")
        val popCatRes = mockMvc.perform(
            post("/api/event-categories")
                .with(adminUser())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createPopulatedCat))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpect(status().isCreated).andReturn()
        val popCatId = UUID.fromString(objectMapper.readTree(popCatRes.response.contentAsString).get("id").asText())
        val popCat = categoryService.find(popCatId)!!

        val savedEvent = eventRepository.save(
            EventProvider.event(title = "Categorized Event", categories = setOf(popCat))
        )

        mockMvc.perform(
            get("/api/event-categories/with-events").accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$[?(@.id == '$emptyCatId')].events.length()").value(0),
            jsonPath("$[?(@.id == '$popCatId')].events.length()").value(1),
        )

        // Delete populated category -> event remains intact
        mockMvc.perform(
            delete("/api/event-categories/$popCatId")
                .with(adminUser())
        ).andExpect(status().isNoContent)

        assertThat(eventRepository.existsById(savedEvent.id!!)).isTrue()
    }
}
