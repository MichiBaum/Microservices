package com.michibaum.chess_service.app.sitemap

import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.database.OpeningRepository
import com.michibaum.chess_service.database.PersonRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

class ChessSitemapUrlProviderUT {

    @Test
    fun `formats event, opening, and person ids into relative chess sitemap paths`() {
        val eventRepository = mockk<EventRepository>()
        val openingRepository = mockk<OpeningRepository>()
        val personRepository = mockk<PersonRepository>()

        val eventId1 = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val eventId2 = UUID.fromString("22222222-2222-2222-2222-222222222222")
        val openingId1 = UUID.fromString("33333333-3333-3333-3333-333333333333")
        val personId1 = UUID.fromString("44444444-4444-4444-4444-444444444444")

        every { eventRepository.findAllIds() } returns listOf(eventId1, eventId2)
        every { openingRepository.findAllIds() } returns listOf(openingId1)
        every { personRepository.findTopIds(ChessSitemapUrlProvider.MAX_PERSON_URLS) } returns listOf(personId1)

        val provider = ChessSitemapUrlProvider(eventRepository, openingRepository, personRepository)
        val urls = provider.provideUrls()

        assertThat(urls).containsExactly(
            "/chess/events/11111111-1111-1111-1111-111111111111",
            "/chess/events/22222222-2222-2222-2222-222222222222",
            "/chess/openings/33333333-3333-3333-3333-333333333333",
            "/chess/persons/44444444-4444-4444-4444-444444444444"
        )
        verify(exactly = 1) { eventRepository.findAllIds() }
        verify(exactly = 1) { openingRepository.findAllIds() }
        verify(exactly = 1) { personRepository.findTopIds(ChessSitemapUrlProvider.MAX_PERSON_URLS) }
    }
}
