package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.TestcontainersConfiguration
import com.michibaum.chess_service.database.AccountRepository
import com.michibaum.chess_service.database.PersonRepository
import com.michibaum.chess_service.domain.AccountProvider
import com.michibaum.chess_service.domain.PersonProvider
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.*

@AutoConfigureMockMvc
@SpringBootTest
@TestcontainersConfiguration
class PersonGetIT {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var personRepository: PersonRepository

    @Autowired
    lateinit var accountRepository: AccountRepository

    @Test
    fun `return specific person with accounts`() {
        // GIVEN
        val savedAccount = accountRepository.save(
            AccountProvider.account(username = "Michi1", person = PersonProvider.person())
        )
        val savedPerson = savedAccount.person!!

        // WHEN
        mockMvc.perform(
            get("/api/persons/${savedPerson.id}")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isOk,
            jsonPath("$.id").value(savedPerson.id.toString()),
            jsonPath("$.firstname").value(savedPerson.firstname),
            jsonPath("$.lastname").value(savedPerson.lastname),
            jsonPath("$.federation").value(savedPerson.federation),
            jsonPath("$.accounts.length()").value(1),
            jsonPath("$.accounts[0].username").value("Michi1"),
        )
    }

    @Test
    fun `person returns notFound if person id not found`() {
        // GIVEN
        val savedPerson = personRepository.save(PersonProvider.person())
        var uuid: UUID
        do {
            uuid = UUID.randomUUID()
        } while (savedPerson.id == uuid)

        // WHEN
        mockMvc.perform(
            get("/api/persons/$uuid")
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isNotFound
        )
    }

    @Test
    fun `person returns badRequest if person id malformed`() {
        // WHEN
        mockMvc.perform(
            get("/api/persons/abc")
                .with(user("user").authorities(SimpleGrantedAuthority("CHESS_SERVICE")))
                .accept(MediaType.APPLICATION_JSON)
        ).andExpectAll(
            status().isBadRequest
        )
    }
}
