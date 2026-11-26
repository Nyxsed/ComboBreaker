package ru.nyxsed.combobreaker.core.model

import java.time.Instant

data class Deck(
    val id: Long,
    val name: String,
    val format: DeckFormat,
    val description: String? = null,
    val source: DeckSource = DeckSource.Manual,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** A deck with aggregated data for list screens. */
data class DeckSummary(
    val deck: Deck,
    val mainboardCardCount: Int,
)

/**
 * Game format of a deck.
 * Stored in the database by [name]: never rename existing entries without a Room migration.
 */
enum class DeckFormat {
    STANDARD,
    PIONEER,
    MODERN,
    LEGACY,
    VINTAGE,
    PAUPER,
    COMMANDER,
    OTHER,
}
