package ru.nyxsed.combobreaker.core.domain.matchup

import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.SideboardAction

/** A deck card and how many matchups use it in their sideboard plan. */
data class CardUseCount(
    val cardId: Long,
    val name: String,
    /** Matchups that bring the card in (or take it out) in at least one play order. */
    val matchupCount: Int,
)

/**
 * Usage of the current deck's sideboard and main deck across all matchups.
 * Cards of the plans that are no longer in the deck are not included.
 */
data class SideboardSummary(
    /** Sideboard cards brought in by at least one matchup, most used first. */
    val broughtIn: List<CardUseCount>,
    /** Main deck cards taken out by at least one matchup, most often first. */
    val takenOut: List<CardUseCount>,
    /** Sideboard cards no matchup brings in, by name. */
    val unused: List<CardUseCount>,
) {
    val hasSideboard: Boolean get() = broughtIn.isNotEmpty() || unused.isNotEmpty()

    /** At least one matchup changes the current deck with its plan. */
    val hasPlans: Boolean get() = broughtIn.isNotEmpty() || takenOut.isNotEmpty()

    companion object {
        val Empty = SideboardSummary(emptyList(), emptyList(), emptyList())
    }
}

/** Summarizes how [plans] use the sideboard and main deck of [deckCards]. */
fun summarizeSideboard(deckCards: List<DeckCard>, plans: List<MatchupPlan>): SideboardSummary {
    val sideboard = deckCards.filter { it.board == DeckBoard.SIDEBOARD && it.quantity > 0 }.distinctBy { it.card.id }
    val mainDeck = deckCards.filter { it.board == DeckBoard.MAIN && it.quantity > 0 }.distinctBy { it.card.id }
    val broughtInCounts = plans.matchupCounts(SideboardAction.IN)
    val takenOutCounts = plans.matchupCounts(SideboardAction.OUT)
    val sideboardUses = sideboard.map { card ->
        CardUseCount(
            cardId = card.card.id,
            name = card.card.name,
            matchupCount = broughtInCounts[card.card.id] ?: 0,
        )
    }
    val mainDeckUses = mainDeck.map { card ->
        CardUseCount(
            cardId = card.card.id,
            name = card.card.name,
            matchupCount = takenOutCounts[card.card.id] ?: 0,
        )
    }
    return SideboardSummary(
        broughtIn = sideboardUses.filter { it.matchupCount > 0 }.mostUsedFirst(),
        takenOut = mainDeckUses.filter { it.matchupCount > 0 }.mostUsedFirst(),
        unused = sideboardUses.filter { it.matchupCount == 0 }.sortedByCardName(),
    )
}

/** Matchups with a positive [action] change per card, each matchup counted once. */
private fun List<MatchupPlan>.matchupCounts(action: SideboardAction): Map<Long, Int> {
    val matchupsByCard = HashMap<Long, MutableSet<Long>>()
    for (plan in this) {
        for (change in plan.changes) {
            if (change.action == action && change.quantity > 0) {
                matchupsByCard.getOrPut(change.card.id) { mutableSetOf() }.add(plan.matchup.id)
            }
        }
    }
    return matchupsByCard.mapValues { it.value.size }
}

private fun List<CardUseCount>.mostUsedFirst(): List<CardUseCount> =
    sortedWith(
        compareByDescending<CardUseCount> { it.matchupCount }
            .thenBy { it.name.lowercase() }
            .thenBy { it.cardId },
    )

private fun List<CardUseCount>.sortedByCardName(): List<CardUseCount> =
    sortedWith(compareBy<CardUseCount> { it.name.lowercase() }.thenBy { it.cardId })
