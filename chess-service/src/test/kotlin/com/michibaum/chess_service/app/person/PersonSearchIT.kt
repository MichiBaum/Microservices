package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.TestcontainersConfiguration
import com.michibaum.chess_service.database.Gender
import com.michibaum.chess_service.database.Person
import com.michibaum.chess_service.database.PersonRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

@AutoConfigureMockMvc
@SpringBootTest
@TestcontainersConfiguration
class PersonSearchIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var personRepository: PersonRepository

    @BeforeEach
    fun cleanup() {
        personRepository.deleteAll()
    }

    @Test
    fun findPersonShouldReturnPersonsMatchingCriteria() {
        personRepository.save(Person(firstname = "John", lastname = "Doe", federation = null, birthday = null, gender = Gender.MALE, accounts = emptySet()))
        personRepository.save(Person(firstname = "Jane", lastname = "Doe", federation = null, birthday = null, gender = Gender.FEMALE, accounts = emptySet()))
        personRepository.save(Person(firstname = "Max", lastname = "Mustermann", federation = null, birthday = null, gender = Gender.MALE, accounts = emptySet()))

        mockMvc.get("/api/persons/search") {
            param("firstname", "John")
            accept = MediaType.APPLICATION_JSON
        }.andExpect {
            status { isOk() }
            content {
                jsonPath("$.length()") { value(1) }
                jsonPath("$[0].firstname") { value("John") }
            }
        }
    }

    @Test
    fun findPersonShouldReturnMultiplePersonsMatchingCriteriaSortedByLastnameAndFirstname() {
        personRepository.save(Person(firstname = "John", lastname = "Doe", federation = null, birthday = null, gender = Gender.MALE, accounts = emptySet()))
        personRepository.save(Person(firstname = "Jane", lastname = "Doe", federation = null, birthday = null, gender = Gender.FEMALE, accounts = emptySet()))

        mockMvc.get("/api/persons/search") {
            param("lastname", "Doe")
            accept = MediaType.APPLICATION_JSON
        }.andExpect {
            status { isOk() }
            content {
                jsonPath("$.length()") { value(2) }
                jsonPath("$[0].firstname") { value("Jane") }
                jsonPath("$[1].firstname") { value("John") }
            }
        }
    }

    @Test
    fun findPersonShouldMatchFirstnameLastnameAndFederationWhenProvided() {
        personRepository.save(Person(firstname = "Magnus", lastname = "Carlsen", federation = "NOR", birthday = null, gender = Gender.MALE, accounts = emptySet()))
        personRepository.save(Person(firstname = "Magnus", lastname = "Carlsen", federation = "SWE", birthday = null, gender = Gender.MALE, accounts = emptySet()))
        personRepository.save(Person(firstname = "Ellen", lastname = "Carlsen", federation = "NOR", birthday = null, gender = Gender.FEMALE, accounts = emptySet()))

        mockMvc.get("/api/persons/search") {
            param("firstname", "mag")
            param("lastname", "carl")
            param("federation", "nor")
            accept = MediaType.APPLICATION_JSON
        }.andExpect {
            status { isOk() }
            content {
                jsonPath("$.length()") { value(1) }
                jsonPath("$[0].firstname") { value("Magnus") }
                jsonPath("$[0].lastname") { value("Carlsen") }
                jsonPath("$[0].federation") { value("NOR") }
            }
        }
    }

    @Test
    fun findPersonShouldReturnEmptyListWhenCriteriaBlankAndRespectPageSize() {
        personRepository.save(Person(firstname = "Anna", lastname = "Player", federation = "CHE", birthday = null, gender = Gender.FEMALE, accounts = emptySet()))
        personRepository.save(Person(firstname = "Boris", lastname = "Player", federation = "CHE", birthday = null, gender = Gender.MALE, accounts = emptySet()))

        mockMvc.get("/api/persons/search") {
            param("firstname", "   ")
            accept = MediaType.APPLICATION_JSON
        }.andExpect {
            status { isOk() }
            content { jsonPath("$.length()") { value(0) } }
        }

        mockMvc.get("/api/persons/search") {
            param("lastname", "Player")
            param("pageSize", "1")
            accept = MediaType.APPLICATION_JSON
        }.andExpect {
            status { isOk() }
            content { jsonPath("$.length()") { value(1) } }
        }
    }
}
