package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction

/** One line of a saved plan snapshot, as the plan was at that generation. */
@Serializable
data class MatchupPlanEntrySnapshot(
    val cardId: Long,
    val cardName: String,
    val action: SideboardAction,
    val quantity: Int,
    val playOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
)

/**
 * The plan and advice of a matchup as one generation left them. Kept with the generation so an
 * older plan stays readable after the matchup is edited or regenerated.
 */
@Serializable
data class MatchupPlanSnapshot(
    val entries: List<MatchupPlanEntrySnapshot> = emptyList(),
    /** Advice when we are on the play. */
    val notes: String = "",
    /** Advice when we are on the draw. */
    val notesOnTheDraw: String = "",
) {
    fun notes(order: PlayOrder): String = if (order == PlayOrder.ON_THE_PLAY) notes else notesOnTheDraw

    fun entries(order: PlayOrder, action: SideboardAction): List<MatchupPlanEntrySnapshot> =
        entries.filter { it.playOrder == order && it.action == action }
}

/** One saved AI generation of a matchup. Generations are kept oldest last in lists. */
data class MatchupAiVersion(
    val id: Long,
    val matchupId: Long,
    val isActive: Boolean,
    /** `null` for the plan a matchup had before its first AI generation (a manual plan). */
    val info: MatchupAiInfo?,
    /** `null` only for an old row stored before plan snapshots were kept. */
    val plan: MatchupPlanSnapshot? = null,
)
