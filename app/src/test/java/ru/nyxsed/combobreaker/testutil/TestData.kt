package ru.nyxsed.combobreaker.testutil

import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.model.Matchup
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange
import ru.nyxsed.combobreaker.core.model.SideboardAction
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Fixtures for tests only. */
object TestData {
    val NOW: Instant = Instant.parse("2026-01-01T10:00:00Z")
    val CLOCK: Clock = Clock.fixed(NOW, ZoneOffset.UTC)

    fun deck(
        id: Long = 1,
        name: String = "Test deck $id",
        format: DeckFormat = DeckFormat.MODERN,
        isActive: Boolean = false,
    ) = Deck(
        id = id,
        name = name,
        format = format,
        isActive = isActive,
        createdAt = NOW,
        updatedAt = NOW,
    )

    fun summary(
        id: Long = 1,
        name: String = "Test deck $id",
        format: DeckFormat = DeckFormat.MODERN,
        cards: Int = 60,
    ) = DeckSummary(deck(id, name, format), deckCardCount = cards, sideboardCardCount = 0, commanderNames = emptyList())

    fun deckCard(cardId: Long, name: String, quantity: Int, board: DeckBoard) =
        DeckCard(Card(id = cardId, name = name), quantity, board)

    fun matchup(id: Long = 1, deckId: Long = 1, opponent: String = "Opponent $id", notes: String? = null) = Matchup(
        id = id,
        deckId = deckId,
        opponentName = opponent,
        format = DeckFormat.MODERN,
        notes = notes,
        createdAt = NOW,
        updatedAt = NOW,
    )

    fun plan(
        id: Long = 1,
        deckId: Long = 1,
        opponent: String = "Opponent $id",
        notes: String? = null,
        changes: List<MatchupSideboardChange> = emptyList(),
    ) = MatchupPlan(matchup(id, deckId, opponent, notes), changes)

    fun change(cardId: Long, name: String, action: SideboardAction, quantity: Int, matchupId: Long = 1) =
        MatchupSideboardChange(cardId * 10, matchupId, Card(id = cardId, name = name), action, quantity)
}
