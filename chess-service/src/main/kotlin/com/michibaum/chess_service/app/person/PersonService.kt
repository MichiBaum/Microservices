package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.database.Account
import com.michibaum.chess_service.database.Person
import com.michibaum.chess_service.database.PersonRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.*
import kotlin.jvm.optionals.getOrNull

@Service
class PersonService(
    private val personRepository: PersonRepository,
) {

    fun connectAccount(person: Person, account: Account): Person {
        val newPerson = Person(
            firstname = person.firstname,
            lastname = person.lastname,
            accounts = person.accounts + account,
            id = person.id,
            federation = person.federation,
            birthday = person.birthday,
            gender = person.gender
        )
        return personRepository.save(newPerson)
    }

    fun connectAccounts(person: Person, accounts: List<Account>): Person {
        val newPerson = Person(
            firstname = person.firstname,
            lastname = person.lastname,
            accounts = person.accounts + accounts,
            id = person.id,
            federation = person.federation,
            birthday = person.birthday,
            gender = person.gender
        )
        return personRepository.save(newPerson)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun search(searchDto: PersonSearchDto): List<Person> {
        if (!searchDto.hasCriteria()) {
            return emptyList()
        }
        val page = personRepository.findAll(searchDto.getSpecification(), searchDto.getPageable())
        val orderedIds = page.content.mapNotNull { it.id }
        if (orderedIds.isEmpty()) {
            return emptyList()
        }
        val personsById = personRepository.findAllEagerAccountsByIdIn(orderedIds).associateBy { it.id }
        return orderedIds.mapNotNull { personsById[it] }
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun getAllEagerAccounts(): List<Person> =
        personRepository.findAllEagerAccounts()

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun exists(uuid: UUID): Boolean =
        personRepository.existsById(uuid)

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun find(uuid: UUID): Person? =
        personRepository.findById(uuid).getOrNull()

    @Transactional(propagation = Propagation.REQUIRED, readOnly = true)
    fun findEagerAccounts(uuid: UUID): Person? =
        personRepository.findByIdEagerAccounts(uuid)

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun update(person: Person, personDto: WritePersonDto): Person {
        val newPerson = Person(
            firstname = personDto.firstname,
            lastname = personDto.lastname,
            federation = personDto.federation,
            birthday = personDto.birthday?.let { LocalDate.parse(it) },
            gender = personDto.gender,
            accounts = person.accounts,
            id = person.id
        )
        return personRepository.save(newPerson)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun create(personDto: WritePersonDto): Person {
        val newPerson = Person(
            firstname = personDto.firstname,
            lastname = personDto.lastname,
            federation = personDto.federation,
            birthday = personDto.birthday?.let { LocalDate.parse(it) },
            gender = personDto.gender,
            accounts = emptySet(),
        )
        return personRepository.save(newPerson)
    }

    @Transactional(propagation = Propagation.REQUIRED, readOnly = false, isolation = Isolation.REPEATABLE_READ)
    fun updateById(id: UUID, personDto: WritePersonDto): Person {
        val existing = findEagerAccounts(id) ?: throw PersonNotFoundException(id)
        return update(existing, personDto)
    }

}