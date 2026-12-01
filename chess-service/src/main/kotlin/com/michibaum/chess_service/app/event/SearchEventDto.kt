package com.michibaum.chess_service.app.event

import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.Event
import com.michibaum.chess_service.database.EventCategory
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.EventOrganizer
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.TimeControlCategory
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.CriteriaQuery
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification

data class SearchEventDto(
    val title: String? = null,
    val category: String? = null,
    val location: String? = null,
    val organizer: String? = null,
    val eventMode: EventMode? = null,
    val platform: ChessPlatform? = null,
    val timeControlCategory: TimeControlCategory? = null,
    val variant: GameVariant? = null,
    val url: Boolean? = null,
    val embedUrl: Boolean? = null,
    val pageNumber: Int = 0,
    val pageSize: Int = DEFAULT_PAGE_SIZE,
) {

    fun getSpecification(): Specification<Event> =
        Specification { root: Root<Event>, query: CriteriaQuery<*>?, builder: CriteriaBuilder ->
            query?.distinct(true)
            builder.and(*getPredicates(root, builder).toTypedArray())
        }

    private fun getPredicates(root: Root<Event>, builder: CriteriaBuilder): List<Predicate> {
        val predicates = mutableListOf<Predicate>()

        title?.trim()?.takeIf { it.isNotEmpty() }?.let { value ->
            predicates.add(
                builder.like(
                    builder.lower(root.get("title")),
                    "%${escapeLike(value.lowercase())}%",
                    '\\'
                )
            )
        }

        category?.trim()?.takeIf { it.isNotEmpty() }?.let { value ->
            val categoryJoin = root.join<Event, EventCategory>("categories")
            predicates.add(
                builder.like(
                    builder.lower(categoryJoin.get("name")),
                    "%${escapeLike(value.lowercase())}%",
                    '\\'
                )
            )
        }

        location?.trim()?.takeIf { it.isNotEmpty() }?.let { value ->
            predicates.add(
                builder.like(
                    builder.lower(root.get("location")),
                    "%${escapeLike(value.lowercase())}%",
                    '\\'
                )
            )
        }

        organizer?.trim()?.takeIf { it.isNotEmpty() }?.let { value ->
            val organizerJoin = root.join<Event, EventOrganizer>("organizer")
            predicates.add(
                builder.like(
                    builder.lower(organizerJoin.get("name")),
                    "%${escapeLike(value.lowercase())}%",
                    '\\'
                )
            )
        }

        eventMode?.let { mode ->
            predicates.add(builder.equal(root.get<EventMode>("eventMode"), mode))
        }

        platform?.let { p ->
            val platformJoin = root.join<Event, ChessPlatform>("platforms")
            predicates.add(builder.equal(platformJoin, p))
        }

        timeControlCategory?.let { tc ->
            val tcJoin = root.join<Event, TimeControlCategory>("timeControlCategories")
            predicates.add(builder.equal(tcJoin, tc))
        }

        variant?.let { v ->
            val variantJoin = root.join<Event, GameVariant>("variants")
            predicates.add(builder.equal(variantJoin, v))
        }

        url?.let { hasUrl ->
            val urlPath = root.get<String?>("url")
            val nonEmpty = builder.and(
                builder.isNotNull(urlPath),
                builder.notEqual(builder.trim(urlPath), "")
            )
            predicates.add(if (hasUrl) nonEmpty else builder.not(nonEmpty))
        }

        embedUrl?.let { hasEmbedUrl ->
            val embedUrlPath = root.get<String?>("embedUrl")
            val nonEmpty = builder.and(
                builder.isNotNull(embedUrlPath),
                builder.notEqual(builder.trim(embedUrlPath), "")
            )
            predicates.add(if (hasEmbedUrl) nonEmpty else builder.not(nonEmpty))
        }

        return predicates
    }

    fun getPageable(): PageRequest =
        PageRequest.of(
            pageNumber.coerceAtLeast(0),
            pageSize.coerceIn(1, MAX_PAGE_SIZE),
            Sort.by(Sort.Order.desc("dateFrom"), Sort.Order.asc("title"))
        )

    private fun escapeLike(input: String): String =
        input
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    companion object {
        const val DEFAULT_PAGE_SIZE = 50
        const val MAX_PAGE_SIZE = 100
    }
}