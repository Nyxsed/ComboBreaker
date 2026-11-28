package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction

/**
 * Matchups of decks and their sideboard plans. Flows emit the current data and every later change;
 * failures are delivered as [ru.nyxsed.combobreaker.core.domain.error.AppException].
 *
 * The repository only stores data: business validation of a plan against the deck is done by
 * [ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase].
 */
interface MatchupRepository {
    /** Matchups of one deck only, ordered by opponent name. */
    fun observeDeckMatchups(deckId: Long): Flow<List<MatchupPlan>>

    suspend fun getMatchup(matchupId: Long): AppResult<MatchupPlan>

    /** Creates a matchup for [MatchupContent.deckId]; returns its id. */
    suspend fun createMatchup(content: MatchupContent): AppResult<Long>

    /**
     * Replaces the matchup and its whole plan in one transaction. Fails with `NotFound` if the
     * matchup does not exist or belongs to another deck (a matchup never moves between decks).
     */
    suspend fun updateMatchup(matchupId: Long, content: MatchupContent): AppResult<Unit>

    /** Creates a copy of the matchup (same deck, same plan) with a new name; returns its id. */
    suspend fun copyMatchup(matchupId: Long, newOpponentName: String): AppResult<Long>

    suspend fun deleteMatchup(matchupId: Long): AppResult<Unit>
}

/** Matchup data ready to be stored. */
data class MatchupContent(
    val deckId: Long,
    val opponentName: String,
    val format: DeckFormat,
    /** Advice on the play. */
    val notes: String?,
    /** At most one entry per (play order, card, action), quantities are positive. */
    val entries: List<SideboardEntry>,
    /** Advice on the draw. */
    val notesOnTheDraw: String? = null,
)

/** One line of a sideboard plan. */
data class SideboardEntry(
    val cardId: Long,
    val action: SideboardAction,
    val quantity: Int,
    val playOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
)
