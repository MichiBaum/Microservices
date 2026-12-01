package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.app.event.EventService
import com.michibaum.chess_service.app.eventcategory.EventCategoryConverter
import com.michibaum.chess_service.app.eventcategory.EventCategoryDto
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerConverter
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerDto
import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.Event
import com.michibaum.chess_service.database.EventCategory
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.EventOrganizer
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.Gender
import com.michibaum.chess_service.database.Person
import com.michibaum.chess_service.database.TimeControlCategory
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

class PersonProfileFacadeUT {

    private val personService: PersonService = mockk()
    private val personConverter: PersonConverter = mockk()
    private val eventService: EventService = mockk()
    private val eventCategoryConverter: EventCategoryConverter = mockk()
    private val eventOrganizerConverter: EventOrganizerConverter = mockk()

    private val facade = PersonProfileFacade(
        personService = personService,
        personConverter = personConverter,
        eventService = eventService,
        eventCategoryConverter = eventCategoryConverter,
        eventOrganizerConverter = eventOrganizerConverter,
    )

    @Test
    fun `should throw PersonNotFoundException when person does not exist on getPerson`() {
        val id = UUID.randomUUID()
        every { personService.findEagerAccounts(id) } returns null

        assertThatThrownBy { facade.getPerson(id) }
            .isInstanceOf(PersonNotFoundException::class.java)
    }

    @Test
    fun `should throw PersonNotFoundException without querying events when person does not exist`() {
        val id = UUID.randomUUID()
        every { personService.exists(id) } returns false

        assertThatThrownBy { facade.getParticipatedEvents(id) }
            .isInstanceOf(PersonNotFoundException::class.java)

        verify(exactly = 0) { eventService.findByParticipantIdEagerDetails(any()) }
    }

    @Test
    fun `should map participated events to read-only PersonEventDto summary`() {
        val personId = UUID.randomUUID()
        val eventId = UUID.randomUUID()
        val catId = UUID.randomUUID()
        val orgId = UUID.randomUUID()
        val category = EventCategory(name = "Rapid", description = "Rapid chess", id = catId)
        val organizer = EventOrganizer(name = "FIDE", url = "https://www.fide.com", id = orgId)
        val event = Event(
            title = "World Rapid 2026",
            location = "New York",
            url = null,
            embedUrl = null,
            dateFrom = LocalDate.of(2026, 12, 26),
            dateTo = LocalDate.of(2026, 12, 28),
            internalComment = "secret admin note",
            eventMode = EventMode.OTB,
            organizer = organizer,
            platforms = setOf(ChessPlatform.FIDE),
            timeControlCategories = setOf(TimeControlCategory.RAPID),
            variants = setOf(GameVariant.STANDARD),
            categories = setOf(category),
            id = eventId,
        )
        val categoryDto = EventCategoryDto(id = catId, title = "Rapid", description = "Rapid chess")
        val organizerDto = EventOrganizerDto(id = orgId, name = "FIDE", url = "https://www.fide.com")

        every { personService.exists(personId) } returns true
        every { eventService.findByParticipantIdEagerDetails(personId) } returns listOf(event)
        every { eventCategoryConverter.toDto(category) } returns categoryDto
        every { eventOrganizerConverter.toDto(organizer) } returns organizerDto

        val result = facade.getParticipatedEvents(personId)

        assertThat(result).containsExactly(
            PersonEventDto(
                id = eventId,
                title = "World Rapid 2026",
                location = "New York",
                dateFrom = "2026-12-26",
                dateTo = "2026-12-28",
                eventMode = EventMode.OTB,
                organizer = organizerDto,
                platforms = listOf(ChessPlatform.FIDE),
                timeControlCategories = listOf(TimeControlCategory.RAPID),
                variants = listOf(GameVariant.STANDARD),
                categories = listOf(categoryDto),
            )
        )
    }

    @Test
    fun `should delegate searchPersons to PersonService and PersonConverter`() {
        val searchDto = PersonSearchDto(firstname = "Magnus", lastname = "Carlsen")
        val personId = UUID.randomUUID()
        val person = Person(
            firstname = "Magnus",
            lastname = "Carlsen",
            federation = "NOR",
            birthday = null,
            gender = Gender.MALE,
            accounts = emptySet(),
            id = personId,
        )
        val expectedDto = PersonDto(
            id = personId,
            firstname = person.firstname,
            lastname = person.lastname,
            gender = Gender.MALE,
        )

        every { personService.search(searchDto) } returns listOf(person)
        every { personConverter.convert(person) } returns expectedDto

        val result = facade.searchPersons(searchDto)

        assertThat(result).containsExactly(expectedDto)
    }
}
