package ru.nyxsed.combobreaker.core.model

import java.time.Instant

/**
 * What the player noticed in a played match of a matchup: whether the advice helped, which cards
 * were really swapped and so on. Free text, written only by the player.
 */
data class MatchupComment(
    val id: Long,
    val matchupId: Long,
    val text: String,
    val createdAt: Instant,
)
