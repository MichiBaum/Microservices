package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.app.event.EventService
import com.michibaum.chess_service.app.eventcategory.EventCategoryConverter
import com.michibaum.chess_service.app.eventcategory.EventCategoryDto
import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.EventCategory
import com.michibaum.chess_service.database.Gender
import com.michibaum.chess_service.domain.EventProvider
import com.michibaum.chess_service.domain.PersonProvider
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

    private val facade = PersonProfileFacade(
        personService = personService,
        personConverter = personConverter,
        eventService = eventService,
        eventCategoryConverter = eventCategoryConverter,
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

        verify(exactly = 0) { eventService.findByParticipantIdEagerCategories(any()) }
    }

    @Test
    fun `should map participated events to read-only PersonEventDto summary`() {
        val personId = UUID.randomUUID()
        val eventId = UUID.randomUUID()
        val catId = UUID.randomUUID()
        val category = EventCategory(name = "Rapid", description = "Rapid chess", id = catId)
        val event = com.michibaum.chess_service.database.Event(
            title = "World Rapid 2026",
            location = "New York",
            url = null,
            embedUrl = null,
            dateFrom = LocalDate.of(2026, 12, 26),
            dateTo = LocalDate.of(2026, 12, 28),
            internalComment = "secret admin note",
            platform = ChessPlatform.FIDE,
            categories = setOf(category),
            id = eventId,
        )
        val categoryDto = EventCategoryDto(id = catId, title = "Rapid", description = "Rapid chess")

        every { personService.exists(personId) } returns true
        every { eventService.findByParticipantIdEagerCategories(personId) } returns listOf(event)
        every { eventCategoryConverter.toDto(category) } returns categoryDto

        val result = facade.getParticipatedEvents(personId)

        assertThat(result).containsExactly(
            PersonEventDto(
                id = eventId,
                title = "World Rapid 2026",
                location = "New York",
                dateFrom = "2026-12-26",
                dateTo = "2026-12-28",
                platform = ChessPlatform.FIDE,
                categories = listOf(categoryDto),
            )
        )
    }

    @Test
    fun `should delegate searchPersons to PersonService and PersonConverter`() {
        val searchDto = PersonSearchDto(firstname = "Magnus", lastname = "Carlsen")
        val personId = UUID.randomUUID()
        val person = com.michibaum.chess_service.database.Person(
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
