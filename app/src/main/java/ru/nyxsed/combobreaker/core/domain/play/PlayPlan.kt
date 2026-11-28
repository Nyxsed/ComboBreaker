package ru.nyxsed.combobreaker.core.domain.play

import ru.nyxsed.combobreaker.core.domain.matchup.SideboardIssue
import ru.nyxsed.combobreaker.core.model.Matchup
import ru.nyxsed.combobreaker.core.model.PlayOrder

/**
 * A prepared matchup as it is read before a game.
 *
 * The matchup ([matchup], its advice) and the card swaps ([guides]) are separate: there is a guide for
 * each play order, and future variants (game 1/2/3, alternatives) may add more.
 */
data class PlayPlan(
    val matchup: Matchup,
    val guides: Map<PlayOrder, SideboardGuide>,
) {
    fun guide(order: PlayOrder): SideboardGuide = guides[order] ?: SideboardGuide(emptyList(), emptyList())
}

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
