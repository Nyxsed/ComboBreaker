package ru.nyxsed.combobreaker.core.domain.play

import ru.nyxsed.combobreaker.core.domain.matchup.SideboardIssue
import ru.nyxsed.combobreaker.core.model.Matchup

/**
 * A prepared matchup as it is read before a game.
 *
 * The matchup ([matchup], its advice) and the card swaps ([guide]) are separate on purpose: future
 * plan variants (play/draw, game 1/2/3, alternatives) mean several guides for one matchup.
 */
data class PlayPlan(
    val matchup: Matchup,
    val guide: SideboardGuide,
)

/** Which cards to swap. */
data class SideboardGuide(
    val cardsIn: List<PlayCard>,
    val cardsOut: List<PlayCard>,
) {
    val totalIn: Int get() = cardsIn.sumOf { it.quantity }
    val totalOut: Int get() = cardsOut.sumOf { it.quantity }

    /** The deck changed after the plan was written and some lines no longer fit it. */
    val needsReview: Boolean get() = (cardsIn + cardsOut).any { it.issue != null }

    val isUnbalanced: Boolean get() = totalIn != totalOut
}

data class PlayCard(
    val cardId: Long,
    val name: String,
    val quantity: Int,
    /** Picture candidates, best first. */
    val imageUrls: List<String>,
    val issue: SideboardIssue? = null,
)
