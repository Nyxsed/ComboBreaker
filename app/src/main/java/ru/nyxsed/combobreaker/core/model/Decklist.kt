package ru.nyxsed.combobreaker.core.model

/** A saved deck with the cards of the requested sections. */
data class Decklist(
    val deckId: Long,
    val name: String,
    val isActive: Boolean,
    val cards: List<DeckCard>,
    val format: DeckFormat,
)
