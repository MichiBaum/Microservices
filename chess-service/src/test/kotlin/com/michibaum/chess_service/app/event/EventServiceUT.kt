package com.michibaum.chess_service.app.event

import com.michibaum.chess_service.app.eventcategory.EventCategoryService
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerService
import com.michibaum.chess_service.database.Event
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.database.GameRepository
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.PersonRepository
import com.michibaum.chess_service.database.TimeControlCategory
import com.michibaum.chess_service.domain.EventProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.domain.Specification
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.*

class EventServiceUT {

    private val eventRepository: EventRepository = mockk()
    private val eventCategoryService: EventCategoryService = mockk()
    private val eventOrganizerService: EventOrganizerService = mockk()
    private val personRepository: PersonRepository = mockk()
    private val gameRepository: GameRepository = mockk()

    private val eventService = EventService(
        eventRepository = eventRepository,
        eventCategoryService = eventCategoryService,
        eventOrganizerService = eventOrganizerService,
        personRepository = personRepository,
        gameRepository = gameRepository,
    )

    @Test
    fun `findRecentAndUpcoming calls repository with inclusive ordered query`() {
        val recent = LocalDate.now().minusMonths(1)
        val upcoming = LocalDate.now().plusMonths(2)
        every {
            eventRepository.findByDateToGreaterThanEqualAndDateFromLessThanEqualOrderByDateFromAscTitleAsc(recent, upcoming)
        } returns emptyList()

        val result = eventService.findRecentAndUpcoming(recent, upcoming)

        assertEquals(0, result.size)
        verify {
            eventRepository.findByDateToGreaterThanEqualAndDateFromLessThanEqualOrderByDateFromAscTitleAsc(recent, upcoming)
        }
    }

    @Test
    fun `create allows OTB event without organizer or platform`() {
        val dto = WriteEventDto(
            title = "Local Club Championship",
            location = "Bern",
            dateFrom = "2026-06-01",
            dateTo = "2026-06-07",
            eventMode = EventMode.OTB,
            organizerId = null,
            platforms = emptySet(),
            timeControlCategories = setOf(TimeControlCategory.CLASSICAL),
            variants = setOf(GameVariant.STANDARD),
        )
        val savedSlot = slot<Event>()
        every { eventCategoryService.findAllById(emptyList()) } returns emptyList()
        every { personRepository.findAllById(emptyList()) } returns emptyList()
        every { eventRepository.save(capture(savedSlot)) } answers { savedSlot.captured }

        val created = eventService.create(dto)

        assertThat(created.title).isEqualTo("Local Club Championship")
        assertThat(created.organizer).isNull()
        assertThat(created.platforms).isEmpty()
        assertThat(created.eventMode).isEqualTo(EventMode.OTB)
        assertThat(created.timeControlCategories).containsExactly(TimeControlCategory.CLASSICAL)
        assertThat(created.variants).containsExactly(GameVariant.STANDARD)
    }

    @Test
    fun `create rejects end date before start date`() {
        val dto = WriteEventDto(
            title = "Inverted Dates Open",
            location = "Zurich",
            dateFrom = "2026-06-10",
            dateTo = "2026-06-05",
        )

        assertThatThrownBy { eventService.create(dto) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("must not be before start date")
    }

    @Test
    fun `create rejects impossible calendar date`() {
        val dto = WriteEventDto(
            title = "Invalid Calendar Date Open",
            location = "Zurich",
            dateFrom = "2026-02-31",
            dateTo = "2026-03-02",
        )

        assertThatThrownBy { eventService.create(dto) }
            .isInstanceOf(DateTimeParseException::class.java)
    }

    @Test
    fun `search preserves page order when hydrating eager details`() {
        val id1 = UUID.randomUUID()
        val id2 = UUID.randomUUID()
        val e1 = Event(
            title = "Newer Event",
            location = null,
            url = null,
            embedUrl = null,
            dateFrom = LocalDate.of(2026, 7, 1),
            dateTo = LocalDate.of(2026, 7, 5),
            internalComment = "",
            id = id1,
        )
        val e2 = Event(
            title = "Older Event",
            location = null,
            url = null,
            embedUrl = null,
            dateFrom = LocalDate.of(2026, 5, 1),
            dateTo = LocalDate.of(2026, 5, 5),
            internalComment = "",
            id = id2,
        )

        every {
            eventRepository.findAll(any<Specification<Event>>(), any<Pageable>())
        } returns PageImpl(listOf(e1, e2))
        every {
            eventRepository.findAllEagerDetailsByIdIn(listOf(id1, id2))
        } returns listOf(e2, e1) // returned out-of-order by IN query

        val results = eventService.search(SearchEventDto(title = "Event"))

        assertThat(results.map { it.id }).containsExactly(id1, id2)
    }
}
