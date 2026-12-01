package com.michibaum.chess_service.app.eventorganizer

import com.michibaum.chess_service.database.EventOrganizer
import com.michibaum.chess_service.database.EventOrganizerRepository
import com.michibaum.chess_service.database.EventRepository
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.util.*

class EventOrganizerServiceUT {

    private val eventOrganizerRepository: EventOrganizerRepository = mockk()
    private val eventRepository: EventRepository = mockk()
    private val service = EventOrganizerService(eventOrganizerRepository, eventRepository)

    @Test
    fun `create trims name and normalizes blank url to null`() {
        val savedSlot = slot<EventOrganizer>()
        every { eventOrganizerRepository.existsByNameIgnoreCase("FIDE") } returns false
        every { eventOrganizerRepository.save(capture(savedSlot)) } answers { savedSlot.captured }

        val created = service.create(WriteEventOrganizerDto(name = "  FIDE  ", url = "   "))

        assertThat(created.name).isEqualTo("FIDE")
        assertThat(created.url).isNull()
    }

    @Test
    fun `create throws EventOrganizerConflictException when name already exists`() {
        every { eventOrganizerRepository.existsByNameIgnoreCase("FIDE") } returns true

        assertThatThrownBy { service.create(WriteEventOrganizerDto(name = "FIDE")) }
            .isInstanceOf(EventOrganizerConflictException::class.java)
    }

    @Test
    fun `delete nullifies organizer on events before deleting organizer`() {
        val id = UUID.randomUUID()
        val organizer = EventOrganizer(name = "St. Louis Chess Club", url = "https://saintlouischessclub.org", id = id)
        every { eventOrganizerRepository.findById(id) } returns Optional.of(organizer)
        every { eventRepository.nullifyOrganizer(organizer) } just Runs
        every { eventOrganizerRepository.delete(organizer) } just Runs

        service.delete(id)

        verify(exactly = 1) { eventRepository.nullifyOrganizer(organizer) }
        verify(exactly = 1) { eventOrganizerRepository.delete(organizer) }
    }

    @Test
    fun `delete throws EventOrganizerNotFoundException when organizer does not exist`() {
        val id = UUID.randomUUID()
        every { eventOrganizerRepository.findById(id) } returns Optional.empty()

        assertThatThrownBy { service.delete(id) }
            .isInstanceOf(EventOrganizerNotFoundException::class.java)
    }
}
