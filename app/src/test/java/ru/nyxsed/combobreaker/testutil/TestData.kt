package ru.nyxsed.combobreaker.testutil

import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.model.Matchup
import java.time.Instant

/** Fixtures for tests only. */
object TestData {
    val NOW: Instant = Instant.parse("2026-01-01T10:00:00Z")

    fun deck(id: Long = 1, name: String = "Test deck $id") = Deck(
        id = id,
        name = name,
        format = DeckFormat.MODERN,
        createdAt = NOW,
        updatedAt = NOW,
    )

    fun summary(id: Long = 1, cards: Int = 60) = DeckSummary(deck(id), cards)

    fun deckCard(cardId: Long, name: String, quantity: Int, board: DeckBoard) =
        DeckCard(Card(id = cardId, name = name), quantity, board)

    fun matchup(id: Long = 1, deckId: Long = 1, opponent: String = "Opponent $id") = Matchup(
        id = id,
        deckId = deckId,
        opponentName = opponent,
        createdAt = NOW,
        updatedAt = NOW,
    )
}
