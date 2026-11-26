package ru.nyxsed.combobreaker.core.model

import java.time.Instant

/** A plan of one deck against a specific opponent deck or archetype. */
data class Matchup(
    val id: Long,
    val deckId: Long,
    val opponentName: String,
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

/** Stored in the database by [name]: never rename existing entries without a Room migration. */
enum class SideboardAction {
    IN,
    OUT,
}
