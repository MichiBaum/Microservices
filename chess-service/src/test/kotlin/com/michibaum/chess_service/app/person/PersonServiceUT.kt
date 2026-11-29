package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.database.PersonRepository
import com.michibaum.chess_service.domain.AccountProvider
import com.michibaum.chess_service.domain.PersonProvider
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class PersonServiceUT{

    private val personRepository: PersonRepository = mockk()
    private val personService: PersonService = PersonService(personRepository)

    @Test
    fun `connect first account`(){
        // GIVEN
        val person = PersonProvider.person()
        val account = AccountProvider.account()

        every { personRepository.save(any()) } returnsArgument 0

        // WHEN
        val result = personService.connectAccount(person, account)

        // THEN
        Assertions.assertEquals(1, result.accounts.size)
    }

    @Test
    fun `connect second account`(){
        // GIVEN
        val account = AccountProvider.account()
        val person = PersonProvider.person(setOf(account))
        val secondAccount = AccountProvider.account()

        every { personRepository.save(any()) } returnsArgument 0

        // WHEN
        val result = personService.connectAccount(person, secondAccount)

        // THEN
        Assertions.assertEquals(2, result.accounts.size)
    }

    @Test
    fun `connect multiple account`(){
        // GIVEN
        val person = PersonProvider.person()
        val account = AccountProvider.account()
        val secondAccount = AccountProvider.account()

        every { personRepository.save(any()) } returnsArgument 0

        // WHEN
        val result = personService.connectAccounts(person, listOf(account, secondAccount))

        // THEN
        Assertions.assertEquals(2, result.accounts.size)
    }

    @Test
    fun `connect multiple account when one is connected`(){
        // GIVEN
        val account = AccountProvider.account()
        val secondAccount = AccountProvider.account()
        val person = PersonProvider.person(setOf(account, secondAccount))

        val additionalAccount = AccountProvider.account()
        val additionalSecondAccount = AccountProvider.account()

        every { personRepository.save(any()) } returnsArgument 0

        // WHEN
        val result = personService.connectAccounts(person, listOf(additionalAccount, additionalSecondAccount))

        // THEN
        Assertions.assertEquals(4, result.accounts.size)
    }

    @Test
    fun `should return empty list without querying repository when search criteria are blank`() {
        val result = personService.search(PersonSearchDto(firstname = " ", lastname = "", federation = null))

        Assertions.assertTrue(result.isEmpty())
    }

    @Test
    fun `should preserve paginated ID order when loading eager accounts in search`() {
        val id1 = java.util.UUID.randomUUID()
        val id2 = java.util.UUID.randomUUID()
        val person1 = com.michibaum.chess_service.database.Person(
            firstname = "Jane",
            lastname = "Doe",
            federation = "CHE",
            birthday = null,
            gender = com.michibaum.chess_service.database.Gender.FEMALE,
            accounts = emptySet(),
            id = id1,
        )
        val person2 = com.michibaum.chess_service.database.Person(
            firstname = "John",
            lastname = "Doe",
            federation = "CHE",
            birthday = null,
            gender = com.michibaum.chess_service.database.Gender.MALE,
            accounts = emptySet(),
            id = id2,
        )
        val searchDto = PersonSearchDto(lastname = "Doe", pageSize = 500)

        every {
            personRepository.findAll(
                any<org.springframework.data.jpa.domain.Specification<com.michibaum.chess_service.database.Person>>(),
                match<org.springframework.data.domain.Pageable> { it.pageSize == PersonSearchDto.MAX_PAGE_SIZE }
            )
        } returns org.springframework.data.domain.PageImpl(listOf(person1, person2))
        every { personRepository.findAllEagerAccountsByIdIn(listOf(id1, id2)) } returns listOf(person2, person1)

        val result = personService.search(searchDto)

        Assertions.assertEquals(listOf(id1, id2), result.map { it.id })
    }

}