package com.michibaum.chess_service.app.event

import com.michibaum.authentication_library.Security
import com.michibaum.authentication_library.anyOf
import com.michibaum.chess_service.app.eventcategory.EventCategoryService
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerService
import com.michibaum.chess_service.database.Event
import com.michibaum.chess_service.database.EventCategory
import com.michibaum.chess_service.database.EventOrganizer
import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.database.GameRepository
import com.michibaum.chess_service.database.Person
import com.michibaum.chess_service.database.PersonRepository
import com.michibaum.permission_library.Permissions
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.*
import kotlin.jvm.optionals.getOrNull

@Service
class EventService(
    private val eventRepository: EventRepository,
    private val eventCategoryService: EventCategoryService,
    private val eventOrganizerService: EventOrganizerService,
    private val personRepository: PersonRepository,
    private val gameRepository: GameRepository,
) {

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun findAllEagerDetails(): List<Event> =
        eventRepository.findAllEagerDetails()

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun find(id: UUID): Event? =
        eventRepository.findById(id).getOrNull()

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun findEagerDetails(id: UUID): Event? =
        eventRepository.findByIdEagerDetails(id)

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun findEagerParticipants(id: UUID): Event? =
        eventRepository.findByIdEagerParticipantsAndAccounts(id)

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun findByParticipantIdEagerDetails(personId: UUID): List<Event> =
        eventRepository.findByParticipantsIdEagerDetails(personId)

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun findRecentAndUpcoming(recent: LocalDate, upcoming: LocalDate): List<Event> =
        eventRepository.findByDateToGreaterThanEqualAndDateFromLessThanEqualOrderByDateFromAscTitleAsc(recent, upcoming)

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun search(param: SearchEventDto): List<Event> {
        val page = eventRepository.findAll(param.getSpecification(), param.getPageable())
        val orderedIds = page.content.mapNotNull { it.id }
        if (orderedIds.isEmpty()) {
            return emptyList()
        }
        val eventsById = eventRepository.findAllEagerDetailsByIdIn(orderedIds)
            .associateBy { it.idOrThrow() }
        return orderedIds.mapNotNull { eventsById[it] }
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun create(dto: WriteEventDto): Event {
        val (parsedDateFrom, parsedDateTo) = parseAndValidateDates(dto.dateFrom, dto.dateTo)
        val organizer = resolveOrganizer(dto.organizerId)
        val categories = getCategories(dto.categoryIds)
        val participants = getPersons(dto.participantsIds)

        val authentication = Security.authentication
        val internalComment = if (authentication != null && authentication.anyOf(Permissions.CHESS_SERVICE_ADMIN))
            dto.internalComment ?: ""
        else
            ""

        val event = Event(
            title = dto.title.trim(),
            location = dto.location?.trim()?.takeIf { it.isNotEmpty() },
            url = dto.url?.trim()?.takeIf { it.isNotEmpty() },
            embedUrl = dto.embedUrl?.trim()?.takeIf { it.isNotEmpty() },
            dateFrom = parsedDateFrom,
            dateTo = parsedDateTo,
            internalComment = internalComment,
            eventMode = dto.eventMode,
            organizer = organizer,
            platforms = dto.platforms,
            timeControlCategories = dto.timeControlCategories,
            variants = dto.variants,
            categories = categories,
            participants = participants,
        )
        return eventRepository.save(event)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun update(event: Event, dto: WriteEventDto): Event {
        val (parsedDateFrom, parsedDateTo) = parseAndValidateDates(dto.dateFrom, dto.dateTo)
        val organizer = resolveOrganizer(dto.organizerId)
        val categories = getCategories(dto.categoryIds)
        val participants = getPersons(dto.participantsIds)

        val authentication = Security.authentication
        val internalComment = if (authentication != null && authentication.anyOf(Permissions.CHESS_SERVICE_ADMIN))
            dto.internalComment ?: ""
        else
            event.internalComment

        val newEvent = Event(
            title = dto.title.trim(),
            location = dto.location?.trim()?.takeIf { it.isNotEmpty() },
            url = dto.url?.trim()?.takeIf { it.isNotEmpty() },
            embedUrl = dto.embedUrl?.trim()?.takeIf { it.isNotEmpty() },
            dateFrom = parsedDateFrom,
            dateTo = parsedDateTo,
            internalComment = internalComment,
            eventMode = dto.eventMode,
            organizer = organizer,
            platforms = dto.platforms,
            timeControlCategories = dto.timeControlCategories,
            variants = dto.variants,
            categories = categories,
            participants = participants,
            id = event.id,
        )

        return eventRepository.save(newEvent)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun updateById(id: UUID, dto: WriteEventDto): Event {
        val existing = find(id) ?: throw EventNotFoundException(id)
        return update(existing, dto)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun delete(event: Event) {
        gameRepository.nullifyEvent(event)
        eventRepository.delete(event)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun deleteById(id: UUID) {
        val event = find(id) ?: throw EventNotFoundException(id)
        delete(event)
    }

    private fun parseAndValidateDates(dateFromStr: String, dateToStr: String): Pair<LocalDate, LocalDate> {
        val parsedDateFrom = LocalDate.parse(dateFromStr)
        val parsedDateTo = LocalDate.parse(dateToStr)
        if (parsedDateTo.isBefore(parsedDateFrom)) {
            throw IllegalArgumentException("Event end date ($parsedDateTo) must not be before start date ($parsedDateFrom)")
        }
        return parsedDateFrom to parsedDateTo
    }

    private fun resolveOrganizer(organizerId: String?): EventOrganizer? {
        val trimmed = organizerId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uuid = UUID.fromString(trimmed)
        return eventOrganizerService.find(uuid)
            ?: throw IllegalArgumentException("Event organizer not found: $uuid")
    }

    private fun getPersons(ids: List<String>): MutableSet<Person> {
        val participantsIds = ids.map { UUID.fromString(it) }
        return personRepository.findAllById(participantsIds).toMutableSet()
    }

    private fun getCategories(ids: List<String>): Set<EventCategory> {
        val categoryIds = ids.map { UUID.fromString(it) }
        return eventCategoryService.findAllById(categoryIds).toSet()
    }
}