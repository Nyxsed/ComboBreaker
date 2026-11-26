package ru.nyxsed.combobreaker.core.model

import java.time.Instant

/**
 * A plan of one deck against a specific opponent deck or archetype.
 * A matchup always belongs to exactly one deck ([deckId]); there are no global matchups.
 */
data class Matchup(
    val id: Long,
    val deckId: Long,
    /** Opponent archetype or deck name. */
    val opponentName: String,
    val format: DeckFormat,
    /** Free-form advice: game plan, key cards, removal targets, play/draw notes. */
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** One sideboarding step for a matchup: bring [quantity] copies of [card] in or take them out. */
data class MatchupSideboardChange(
    val id: Long,
    val matchupId: Long,
    val card: Card,
    val action: SideboardAction,
    val quantity: Int,
)

/** A matchup with its sideboard plan. */
data class MatchupPlan(
    val matchup: Matchup,
    val changes: List<MatchupSideboardChange>,
) {
    /** Cards to bring in from the sideboard. */
    val cardsIn: List<MatchupSideboardChange> get() = changes.filter { it.action == SideboardAction.IN }

    /** Cards to take out of the main deck. */
    val cardsOut: List<MatchupSideboardChange> get() = changes.filter { it.action == SideboardAction.OUT }

    val totalIn: Int get() = cardsIn.sumOf { it.quantity }
    val totalOut: Int get() = cardsOut.sumOf { it.quantity }
}

/** Stored in the database by [name]: never rename existing entries without a Room migration. */
enum class SideboardAction {
    /** Sideboard -> main deck. */
    IN,

    /** Main deck -> sideboard. */
    OUT,
}
