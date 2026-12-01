package ru.nyxsed.combobreaker.core.domain.matchup

import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction

/** How many copies of a sideboard card one matchup brings in, for each play order. */
data class MatchupCardUse(
    val matchupId: Long,
    val opponentName: String,
    val onThePlay: Int,
    val onTheDraw: Int,
) {
    val maxQuantity: Int get() = maxOf(onThePlay, onTheDraw)
}

/** Where a sideboard card is brought in: its matchups in the order of the list. */
data class SideboardUsage(val matchups: List<MatchupCardUse>) {
    /** The most copies any matchup brings in, in any play order; 0 for a card no matchup uses. */
    val maxQuantity: Int get() = matchups.maxOfOrNull { it.maxQuantity } ?: 0

    val isUsed: Boolean get() = matchups.isNotEmpty()

    companion object {
        val Unused = SideboardUsage(emptyList())
    }
}

/** Usage of every card that some matchup brings in (action IN), by card id. */
fun List<MatchupPlan>.sideboardUsage(): Map<Long, SideboardUsage> {
    val byCard = LinkedHashMap<Long, MutableList<MatchupCardUse>>()
    for (plan in this) {
        val brought = plan.changes.filter { it.action == SideboardAction.IN && it.quantity > 0 }
        for ((cardId, changes) in brought.groupBy { it.card.id }) {
            fun copies(order: PlayOrder) = changes.filter { it.playOrder == order }.sumOf { it.quantity }
            byCard.getOrPut(cardId) { mutableListOf() } += MatchupCardUse(
                matchupId = plan.matchup.id,
                opponentName = plan.matchup.opponentName,
                onThePlay = copies(PlayOrder.ON_THE_PLAY),
                onTheDraw = copies(PlayOrder.ON_THE_DRAW),
            )
        }
    }
    return byCard.mapValues { SideboardUsage(it.value) }
}
