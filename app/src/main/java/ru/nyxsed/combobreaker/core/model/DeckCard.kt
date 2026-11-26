package ru.nyxsed.combobreaker.core.model

/** A card inside a deck: which card, how many copies and in which part of the deck. */
data class DeckCard(
    val card: Card,
    val quantity: Int,
    val board: DeckBoard,
)

/**
 * Part of a deck a card belongs to.
 * Stored in the database by [name]: never rename existing entries without a Room migration.
 */
enum class DeckBoard {
    MAIN,
    SIDEBOARD,
    COMMANDER,
    MAYBEBOARD,
}
