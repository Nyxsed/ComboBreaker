package ru.nyxsed.combobreaker.core.domain.matchup

import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.SideboardAction

/** Deck section cards of an action are taken from: IN — sideboard, OUT — main deck. */
val SideboardAction.sourceBoard: DeckBoard
    get() = when (this) {
        SideboardAction.IN -> DeckBoard.SIDEBOARD
        SideboardAction.OUT -> DeckBoard.MAIN
    }

/** A rule broken by a sideboard plan; the plan cannot be saved while it has any. */
sealed interface SideboardIssue {
    val cardId: Long
    val action: SideboardAction

    /** The card is not in the section the action takes cards from. */
    data class NotInSection(override val cardId: Long, override val action: SideboardAction) : SideboardIssue

    /** More copies than the section has. */
    data class TooManyCopies(
        override val cardId: Long,
        override val action: SideboardAction,
        val requested: Int,
        val available: Int,
    ) : SideboardIssue

    data class NonPositiveQuantity(override val cardId: Long, override val action: SideboardAction) : SideboardIssue
}

data class SideboardValidation(
    val issues: List<SideboardIssue>,
    val totalIn: Int,
    val totalOut: Int,
) {
    val isValid: Boolean get() = issues.isEmpty()

    /**
     * IN and OUT differ, so the deck size changes after sideboarding. A warning only: whether this is
     * allowed depends on the format and deck (e.g. a main deck larger than the minimum).
     */
    val isUnbalanced: Boolean get() = totalIn != totalOut
}

/**
 * Rules of a sideboard plan against the current deck contents. Pure and stateless: stored plans are
 * re-checked against the latest deck every time they are shown, so deck updates are picked up at once.
 */
object SideboardPlanValidator {

    /** Copies of each card in the section [action] takes cards from. */
    fun availableCopies(deckCards: List<DeckCard>, action: SideboardAction): Map<Long, Int> =
        deckCards
            .filter { it.board == action.sourceBoard }
            .groupBy { it.card.id }
            .mapValues { (_, entries) -> entries.sumOf { it.quantity } }

    fun validate(entries: List<SideboardEntry>, deckCards: List<DeckCard>): SideboardValidation {
        val available = SideboardAction.entries.associateWith { availableCopies(deckCards, it) }
        // The same (card, action) listed twice is checked by the total.
        val totals = entries.groupBy { it.cardId to it.action }
        val issues = totals.mapNotNull { (key, lines) ->
            val (cardId, action) = key
            val requested = lines.sumOf { it.quantity }
            val inSection = available.getValue(action)[cardId] ?: 0
            when {
                lines.any { it.quantity <= 0 } -> SideboardIssue.NonPositiveQuantity(cardId, action)
                inSection == 0 -> SideboardIssue.NotInSection(cardId, action)
                requested > inSection -> SideboardIssue.TooManyCopies(cardId, action, requested, inSection)
                else -> null
            }
        }
        return SideboardValidation(
            issues = issues,
            totalIn = entries.filter { it.action == SideboardAction.IN }.sumOf { it.quantity },
            totalOut = entries.filter { it.action == SideboardAction.OUT }.sumOf { it.quantity },
        )
    }

    /**
     * Makes a plan fit the deck: quantities are lowered to what is available, entries with no copies
     * left are removed. Applied only on explicit user request.
     */
    fun fitToDeck(entries: List<SideboardEntry>, deckCards: List<DeckCard>): List<SideboardEntry> {
        val available = SideboardAction.entries.associateWith { availableCopies(deckCards, it) }
        return entries.mapNotNull { entry ->
            val quantity = minOf(entry.quantity, available.getValue(entry.action)[entry.cardId] ?: 0)
            if (quantity > 0) entry.copy(quantity = quantity) else null
        }
    }
}
