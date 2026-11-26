package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.model.Matchup
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange

/**
 * Matchups of decks and their sideboard plans. Flows emit the current data and every later change;
 * failures are delivered as [ru.nyxsed.combobreaker.core.domain.error.AppException].
 */
interface MatchupRepository {
    fun observeMatchups(deckId: Long): Flow<List<Matchup>>

    /** Emits `null` when the matchup does not exist. */
    fun observeMatchup(matchupId: Long): Flow<Matchup?>

    fun observeSideboardChanges(matchupId: Long): Flow<List<MatchupSideboardChange>>
}
