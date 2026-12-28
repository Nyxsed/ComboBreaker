package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.MatchGame
import ru.nyxsed.combobreaker.core.model.PlayOrder

/**
 * The player's game log of a matchup. Games are deleted with their matchup (or deck); the seen
 * cards of the second game are passed on to a new AI plan of that matchup.
 */
interface MatchGameRepository {
    /** Newest first; failures are delivered as [ru.nyxsed.combobreaker.core.domain.error.AppException]. */
    fun observeGames(matchupId: Long): Flow<List<MatchGame>>

    /** Fails with `NotFound` when the matchup does not belong to the deck. */
    suspend fun addGame(
        deckId: Long,
        matchupId: Long,
        gameNumber: Int,
        result: GameResult,
        playOrder: PlayOrder,
        seenCards: List<String>,
    ): AppResult<Unit>

    /** Changes an existing record; the date, match and game number stay. */
    suspend fun updateGame(
        deckId: Long,
        matchupId: Long,
        gameId: Long,
        result: GameResult,
        playOrder: PlayOrder,
        seenCards: List<String>,
    ): AppResult<Unit>

    suspend fun deleteGame(gameId: Long): AppResult<Unit>

    /** Distinct opponent cards seen in any recorded game of the matchup, newest records first. */
    suspend fun seenCards(matchupId: Long): AppResult<List<String>>
}
