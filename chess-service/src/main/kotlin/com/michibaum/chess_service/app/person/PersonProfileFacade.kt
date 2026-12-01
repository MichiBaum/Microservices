package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.app.event.EventService
import com.michibaum.chess_service.app.eventcategory.EventCategoryConverter
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerConverter
import com.michibaum.chess_service.database.Event
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Read-model facade for person profile views, decoupling [PersonController] from
 * cross-feature services (events, and future games/openings/statistics).
 */
@Service
class PersonProfileFacade(
    private val personService: PersonService,
    private val personConverter: PersonConverter,
    private val eventService: EventService,
    private val eventCategoryConverter: EventCategoryConverter,
    private val eventOrganizerConverter: EventOrganizerConverter,
) {

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun getPerson(id: UUID): PersonDto {
        val person = personService.findEagerAccounts(id) ?: throw PersonNotFoundException(id)
        return personConverter.convert(person)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun getParticipatedEvents(id: UUID): List<PersonEventDto> {
        if (!personService.exists(id)) {
            throw PersonNotFoundException(id)
        }
        return eventService.findByParticipantIdEagerDetails(id)
            .map(::toPersonEventDto)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun searchPersons(searchDto: PersonSearchDto): List<PersonDto> =
        personService.search(searchDto).map(personConverter::convert)

    private fun toPersonEventDto(event: Event): PersonEventDto =
        PersonEventDto(
            id = event.idOrThrow(),
            title = event.title,
            location = event.location,
            dateFrom = event.dateFrom.toString(),
            dateTo = event.dateTo.toString(),
            eventMode = event.eventMode,
            organizer = event.organizer?.let(eventOrganizerConverter::toDto),
            platforms = event.platforms.sortedBy { it.ordinal },
            timeControlCategories = event.timeControlCategories.sortedBy { it.ordinal },
            variants = event.variants.sortedBy { it.ordinal },
            categories = event.categories.sortedBy { it.name }.map(eventCategoryConverter::toDto),
        )
}
