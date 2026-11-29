package com.michibaum.chess_service.app.person

import com.michibaum.authentication_library.public_endpoints.PublicEndpoint
import com.michibaum.authentication_library.public_endpoints.PublicPattern
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
class PersonController(
    private val personService: PersonService,
    private val personConverter: PersonConverter,
    private val personProfileFacade: PersonProfileFacade,
) {

    @PublicEndpoint
    @GetMapping(value = ["/api/persons"])
    fun persons(): ResponseEntity<List<PersonDto>> {
        val personDtos = personService.getAllEagerAccounts()
            .map(personConverter::convert)
        return ResponseEntity.ok(personDtos)
    }

    @PublicEndpoint(PublicPattern.UUID)
    @GetMapping(value = ["/api/persons/{id}"])
    fun person(@PathVariable id: UUID): ResponseEntity<PersonDto> =
        ResponseEntity.ok(personProfileFacade.getPerson(id))

    @PublicEndpoint(PublicPattern.UUID)
    @GetMapping(value = ["/api/persons/{id}/events"])
    fun personEvents(@PathVariable id: UUID): ResponseEntity<List<PersonEventDto>> =
        ResponseEntity.ok(personProfileFacade.getParticipatedEvents(id))

    @PutMapping(value = ["/api/persons"]) // TODO change to POST
    fun createPerson(@Valid @RequestBody personDto: WritePersonDto): ResponseEntity<PersonDto> {
        val newPerson = personService.create(personDto)
        return ResponseEntity(personConverter.convert(newPerson), HttpStatus.CREATED)
    }

    @PutMapping(value = ["/api/persons/{id}"])
    fun updatePerson(
        @PathVariable id: UUID,
        @Valid @RequestBody personDto: WritePersonDto
    ): ResponseEntity<PersonDto> {
        val updatedPerson = personService.updateById(id, personDto)
        return ResponseEntity.ok(personConverter.convert(updatedPerson))
    }

    @PublicEndpoint
    @GetMapping(value = ["/api/persons/search"])
    fun findPerson(@ModelAttribute personSearchDto: PersonSearchDto): ResponseEntity<List<PersonDto>> =
        ResponseEntity.ok(personProfileFacade.searchPersons(personSearchDto))

}