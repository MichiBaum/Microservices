package com.michibaum.chess_service.app.person

import com.michibaum.chess_service.app.account.GetAccountDto
import com.michibaum.chess_service.app.eventcategory.EventCategoryDto
import com.michibaum.chess_service.app.eventorganizer.EventOrganizerDto
import com.michibaum.chess_service.database.ChessPlatform
import com.michibaum.chess_service.database.EventMode
import com.michibaum.chess_service.database.GameVariant
import com.michibaum.chess_service.database.Gender
import com.michibaum.chess_service.database.Person
import com.michibaum.chess_service.database.TimeControlCategory
import jakarta.persistence.criteria.Predicate
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import java.util.*

data class WritePersonDto(
    @field:NotBlank
    @field:Pattern(regexp = "^[a-zA-Z]+$", message = "Firstname must contain only alphabetic characters")
    val firstname: String,
    @field:NotBlank
    @field:Pattern(regexp = "^[a-zA-Z]+$", message = "Lastname must contain only alphabetic characters")
    val lastname: String,
    val federation: String? = null,
    @field:Pattern(regexp = "^\\d{4}-(0[1-9]|1[012])-(0[1-9]|[12][0-9]|3[01])\$")
    val birthday: String? = null,
    val gender: Gender
)

data class PersonDto(
    val id: UUID,
    val firstname: String,
    val lastname: String,
    val federation: String? = null,
    val birthday: String? = null,
    val gender: Gender,
    val accounts: Set<GetAccountDto> = emptySet(),
)

data class PersonSearchDto(
    val firstname: String? = null,
    val lastname: String? = null,
    val federation: String? = null,
    val pageNumber: Int = 0,
    val pageSize: Int = DEFAULT_PAGE_SIZE,
) {
    fun hasCriteria(): Boolean =
        !firstname.isNullOrBlank() || !lastname.isNullOrBlank() || !federation.isNullOrBlank()

    fun getSpecification(): Specification<Person> =
        Specification { root, _, builder ->
            val predicates = mutableListOf<Predicate>()
            firstname?.trim()?.takeIf { it.isNotEmpty() }?.let { value ->
                predicates.add(
                    builder.like(
                        builder.lower(root.get("firstname")),
                        "%${escapeLike(value.lowercase())}%",
                        '\\'
                    )
                )
            }
            lastname?.trim()?.takeIf { it.isNotEmpty() }?.let { value ->
                predicates.add(
                    builder.like(
                        builder.lower(root.get("lastname")),
                        "%${escapeLike(value.lowercase())}%",
                        '\\'
                    )
                )
            }
            federation?.trim()?.takeIf { it.isNotEmpty() }?.let { value ->
                predicates.add(
                    builder.equal(
                        builder.lower(root.get("federation")),
                        value.lowercase()
                    )
                )
            }
            builder.and(*predicates.toTypedArray())
        }

    fun getPageable(): PageRequest =
        PageRequest.of(
            pageNumber.coerceAtLeast(0),
            pageSize.coerceIn(1, MAX_PAGE_SIZE),
            Sort.by("lastname", "firstname")
        )

    private fun escapeLike(input: String): String =
        input
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    companion object {
        const val DEFAULT_PAGE_SIZE = 50
        const val MAX_PAGE_SIZE = 50
    }
}

data class PersonEventDto(
    val id: UUID,
    val title: String,
    val location: String?,
    val dateFrom: String,
    val dateTo: String,
    val eventMode: EventMode = EventMode.OTB,
    val organizer: EventOrganizerDto? = null,
    val platforms: List<ChessPlatform> = emptyList(),
    val timeControlCategories: List<TimeControlCategory> = emptyList(),
    val variants: List<GameVariant> = emptyList(),
    val categories: List<EventCategoryDto> = emptyList(),
)