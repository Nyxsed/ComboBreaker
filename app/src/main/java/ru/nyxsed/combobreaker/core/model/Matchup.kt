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
    /** Free-form advice when we are on the play: game plan, key cards, removal targets. */
    val notes: String? = null,
    /** The same advice when we are on the draw. */
    val notesOnTheDraw: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    fun notes(order: PlayOrder): String? = when (order) {
        PlayOrder.ON_THE_PLAY -> notes
        PlayOrder.ON_THE_DRAW -> notesOnTheDraw
    }
}

/**
 * Whether we start the game. A matchup has a sideboard plan and advice for each case. Stored in the
 * database by [name]: never rename existing entries without a Room migration.
 */
enum class PlayOrder { ON_THE_PLAY, ON_THE_DRAW }

/** One sideboarding step for a matchup: bring [quantity] copies of [card] in or take them out. */
data class MatchupSideboardChange(
    val id: Long,
    val matchupId: Long,
    val card: Card,
    val action: SideboardAction,
    val quantity: Int,
    val playOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
)

/** A matchup with its sideboard plans for both play orders. */
data class MatchupPlan(
    val matchup: Matchup,
    val changes: List<MatchupSideboardChange>,
) {
    fun changes(order: PlayOrder): List<MatchupSideboardChange> = changes.filter { it.playOrder == order }

    /** Cards to bring in from the sideboard. */
    fun cardsIn(order: PlayOrder): List<MatchupSideboardChange> =
        changes(order).filter { it.action == SideboardAction.IN }

    /** Cards to take out of the main deck. */
    fun cardsOut(order: PlayOrder): List<MatchupSideboardChange> =
        changes(order).filter { it.action == SideboardAction.OUT }

    fun totalIn(order: PlayOrder): Int = cardsIn(order).sumOf { it.quantity }
    fun totalOut(order: PlayOrder): Int = cardsOut(order).sumOf { it.quantity }
}

/** Stored in the database by [name]: never rename existing entries without a Room migration. */
enum class SideboardAction {
    /** Sideboard -> main deck. */
    IN,

    /** Main deck -> sideboard. */
    OUT,
}
