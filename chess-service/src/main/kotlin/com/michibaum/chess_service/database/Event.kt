package com.michibaum.chess_service.database

import jakarta.persistence.*
import java.time.LocalDate
import java.util.*

@Entity
@Table(name = "event")
@NamedEntityGraphs(
    value = [
        NamedEntityGraph(
            name = "with-details",
            attributeNodes = [
                NamedAttributeNode("organizer"),
                NamedAttributeNode("categories"),
                NamedAttributeNode("platforms"),
                NamedAttributeNode("timeControlCategories"),
                NamedAttributeNode("variants"),
            ]
        ),
        NamedEntityGraph(
            name = "with-participants",
            attributeNodes = [NamedAttributeNode("participants")]
        ),
        NamedEntityGraph(
            name = "with-participants-and-accounts",
            attributeNodes = [
                NamedAttributeNode(value = "participants", subgraph = "participants-with-accounts")
            ],
            subgraphs = [
                NamedSubgraph(
                    name = "participants-with-accounts",
                    attributeNodes = [NamedAttributeNode("accounts")]
                )
            ]
        ),
    ],
)
class Event(

    @Column(nullable = false)
    val title: String,

    @Column(nullable = true)
    val location: String?,

    @Column(nullable = true)
    val url: String? = null,

    @Column(nullable = true)
    val embedUrl: String? = null,

    @Column(nullable = false)
    val dateFrom: LocalDate,

    @Column(nullable = false)
    val dateTo: LocalDate,

    @Column(nullable = false, columnDefinition = "TEXT")
    val internalComment: String = "",

    @Enumerated(EnumType.STRING)
    @Column(name = "event_mode", nullable = false)
    val eventMode: EventMode = EventMode.OTB,

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "organizer_id", nullable = true)
    val organizer: EventOrganizer? = null,

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "event_platform_mapping", joinColumns = [JoinColumn(name = "event_id")])
    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false)
    val platforms: Set<ChessPlatform> = emptySet(),

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "event_time_control_mapping", joinColumns = [JoinColumn(name = "event_id")])
    @Enumerated(EnumType.STRING)
    @Column(name = "time_control_category", nullable = false)
    val timeControlCategories: Set<TimeControlCategory> = emptySet(),

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "event_variant_mapping", joinColumns = [JoinColumn(name = "event_id")])
    @Enumerated(EnumType.STRING)
    @Column(name = "variant", nullable = false)
    val variants: Set<GameVariant> = setOf(GameVariant.STANDARD),

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "EVENT_CATEGORY_MAPPING",
        joinColumns = [JoinColumn(name = "event_id")],
        inverseJoinColumns = [JoinColumn(name = "category_id")]
    )
    val categories: Set<EventCategory> = emptySet(),

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "EVENT_PARTICIPANTS_MAPPING",
        joinColumns = [JoinColumn(name = "event_id")],
        inverseJoinColumns = [JoinColumn(name = "person_id")]
    )
    val participants: Set<Person> = emptySet(),

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
) {
    fun idOrThrow(): UUID = id ?: throw IdNullException()
}