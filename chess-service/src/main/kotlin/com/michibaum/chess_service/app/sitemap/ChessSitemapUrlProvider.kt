package com.michibaum.chess_service.app.sitemap

import com.michibaum.chess_service.database.EventRepository
import com.michibaum.chess_service.database.OpeningRepository
import com.michibaum.chess_service.database.PersonRepository
import com.michibaum.gateway_discovery.sitemap.SitemapUrlProvider
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ChessSitemapUrlProvider(
    private val eventRepository: EventRepository,
    private val openingRepository: OpeningRepository,
    private val personRepository: PersonRepository
) : SitemapUrlProvider {

    @Transactional(readOnly = true)
    override fun provideUrls(): List<String> {
        val eventUrls = eventRepository.findAllIds().map { "/chess/events/$it" }
        val openingUrls = openingRepository.findAllIds().map { "/chess/openings/$it" }
        val personUrls = personRepository.findTopIds(MAX_PERSON_URLS).map { "/chess/persons/$it" }
        return eventUrls + openingUrls + personUrls
    }

    companion object {
        const val MAX_PERSON_URLS = 10_000
    }
}
