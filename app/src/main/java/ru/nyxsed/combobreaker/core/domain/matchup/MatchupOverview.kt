package ru.nyxsed.combobreaker.core.domain.matchup

import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange

/** A saved matchup together with the result of checking it against the current deck. */
data class MatchupOverview(
    val plan: MatchupPlan,
    val validation: SideboardValidation,
) {
    val id: Long get() = plan.matchup.id
    val hasNotes: Boolean
        get() = !plan.matchup.notes.isNullOrBlank() || !plan.matchup.notesOnTheDraw.isNullOrBlank()

    /** The plan no longer fits the deck and should be revised. */
    val needsReview: Boolean get() = !validation.isValid
}

fun MatchupSideboardChange.toEntry() =
    SideboardEntry(cardId = card.id, action = action, quantity = quantity, playOrder = playOrder)

/** Search of a deck's matchups by opponent name (case-insensitive, keeps the order). */
object MatchupSearch {
    fun apply(matchups: List<MatchupOverview>, query: String): List<MatchupOverview> {
        val needle = query.trim()
        if (needle.isEmpty()) return matchups
        return matchups.filter { it.plan.matchup.opponentName.contains(needle, ignoreCase = true) }
    }
}
