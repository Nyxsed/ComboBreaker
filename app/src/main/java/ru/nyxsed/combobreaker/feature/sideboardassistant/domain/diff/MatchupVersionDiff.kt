package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.diff

import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupPlanSnapshot

/** What happened to a card line between two generations. */
enum class DiffKind {
    ADDED,
    REMOVED,
    QUANTITY_CHANGED,
}

/** One card of a plan whose presence or number changed. */
data class CardChange(
    val cardId: Long,
    val cardName: String,
    val action: SideboardAction,
    val playOrder: PlayOrder,
    val kind: DiffKind,
    val before: Int,
    val after: Int,
)

/** The advice of one play order changed. */
data class AdviceChange(
    val playOrder: PlayOrder,
    val before: String,
    val after: String,
)

/** The changes of a generation against the one before it. Computed from stored data only. */
data class MatchupVersionDiff(
    val cardChanges: List<CardChange> = emptyList(),
    val adviceChanges: List<AdviceChange> = emptyList(),
    val assumptionsAdded: List<String> = emptyList(),
    val assumptionsRemoved: List<String> = emptyList(),
    val warningsAdded: List<String> = emptyList(),
    val warningsRemoved: List<String> = emptyList(),
    /** `false` when one of the versions has no plan snapshot to compare. */
    val isPlanCompared: Boolean = true,
) {
    val hasChanges: Boolean
        get() = cardChanges.isNotEmpty() ||
            adviceChanges.isNotEmpty() ||
            assumptionsAdded.isNotEmpty() ||
            assumptionsRemoved.isNotEmpty() ||
            warningsAdded.isNotEmpty() ||
            warningsRemoved.isNotEmpty()
}

object MatchupVersionDiffCalculator {

    /** @param before the older generation, @param after the newer one. */
    fun compare(before: MatchupAiVersion, after: MatchupAiVersion): MatchupVersionDiff {
        val beforePlan = before.plan
        val afterPlan = after.plan
        val isPlanCompared = beforePlan != null && afterPlan != null
        val beforeInfo = before.info
        val afterInfo = after.info
        return MatchupVersionDiff(
            cardChanges = if (isPlanCompared) cardChanges(beforePlan, afterPlan) else emptyList(),
            adviceChanges = if (isPlanCompared) adviceChanges(beforePlan, afterPlan) else emptyList(),
            assumptionsAdded = added(beforeInfo?.assumptions.orEmpty(), afterInfo?.assumptions.orEmpty()),
            assumptionsRemoved = added(afterInfo?.assumptions.orEmpty(), beforeInfo?.assumptions.orEmpty()),
            warningsAdded = added(beforeInfo?.warnings.orEmpty(), afterInfo?.warnings.orEmpty()),
            warningsRemoved = added(afterInfo?.warnings.orEmpty(), beforeInfo?.warnings.orEmpty()),
            isPlanCompared = isPlanCompared,
        )
    }

    private fun cardChanges(before: MatchupPlanSnapshot?, after: MatchupPlanSnapshot?): List<CardChange> {
        if (before == null || after == null) return emptyList()
        return buildList {
            PlayOrder.entries.forEach { order ->
                SideboardAction.entries.forEach { action ->
                    // The same id with another name is another card line: removed and added.
                    val old = before.entries(order, action).associateBy { it.cardId to it.cardName }
                    val new = after.entries(order, action).associateBy { it.cardId to it.cardName }
                    val keys = (old.keys + new.keys).distinct()
                        .sortedWith(compareBy({ it.second.lowercase() }, { it.first }))
                    keys.forEach { key ->
                        val oldQuantity = old[key]?.quantity ?: 0
                        val newQuantity = new[key]?.quantity ?: 0
                        if (oldQuantity == newQuantity) return@forEach
                        val kind = when {
                            oldQuantity == 0 -> DiffKind.ADDED
                            newQuantity == 0 -> DiffKind.REMOVED
                            else -> DiffKind.QUANTITY_CHANGED
                        }
                        add(
                            CardChange(
                                cardId = key.first,
                                cardName = key.second,
                                action = action,
                                playOrder = order,
                                kind = kind,
                                before = oldQuantity,
                                after = newQuantity,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun adviceChanges(before: MatchupPlanSnapshot?, after: MatchupPlanSnapshot?): List<AdviceChange> {
        if (before == null || after == null) return emptyList()
        return PlayOrder.entries.mapNotNull { order ->
            val old = before.notes(order)
            val new = after.notes(order)
            if (old == new) null else AdviceChange(order, old, new)
        }
    }

    private fun added(before: List<String>, after: List<String>): List<String> =
        after.filterNot { it in before.toSet() }.distinct()
}
