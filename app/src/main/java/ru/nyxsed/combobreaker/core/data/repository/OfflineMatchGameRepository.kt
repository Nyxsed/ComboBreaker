package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.MatchGameEntity
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.matchup.formatSeenCards
import ru.nyxsed.combobreaker.core.domain.matchup.parseSeenCards
import ru.nyxsed.combobreaker.core.domain.matchup.seenCards
import ru.nyxsed.combobreaker.core.domain.repository.MatchGameRepository
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.MatchGame
import ru.nyxsed.combobreaker.core.model.PlayOrder
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** [MatchGameRepository] working only with the local Room database. */
class OfflineMatchGameRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
    private val clock: Clock,
) : MatchGameRepository {

    private val dao = db.matchGameDao()

    override fun observeGames(matchupId: Long): Flow<List<MatchGame>> =
        dao.observeForMatchup(matchupId)
            .map { rows -> rows.map { it.toModel() } }
            .mapLocalErrors()

    override suspend fun addGame(
        deckId: Long,
        matchupId: Long,
        gameNumber: Int,
        result: GameResult,
        playOrder: PlayOrder,
        seenCards: List<String>,
    ): AppResult<Unit> = localCall<Unit> {
        if (gameNumber !in MIN_GAME_NUMBER..MAX_GAME_NUMBER) throw AppException(AppError.InvalidData)
        val cards = seenCards.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { CardNames.identityKey(it) }
        db.withTransaction {
            val plan = db.matchupDao().getWithChanges(matchupId) ?: throw AppException(AppError.NotFound)
            if (plan.matchup.deckId != deckId) throw AppException(AppError.NotFound)
            dao.insert(
                MatchGameEntity(
                    deckId = deckId,
                    matchupId = matchupId,
                    gameNumber = gameNumber,
                    result = result.name,
                    playOrder = playOrder.name,
                    seenCards = formatSeenCards(cards),
                    playedAt = clock.millis(),
                ),
            )
        }
    }

    override suspend fun updateGame(
        deckId: Long,
        matchupId: Long,
        gameId: Long,
        result: GameResult,
        playOrder: PlayOrder,
        seenCards: List<String>,
    ): AppResult<Unit> = localCall<Unit> {
        val cards = seenCards.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { CardNames.identityKey(it) }
        val changed = dao.update(
            id = gameId,
            deckId = deckId,
            matchupId = matchupId,
            result = result.name,
            playOrder = playOrder.name,
            seenCards = formatSeenCards(cards),
        )
        if (changed == 0) throw AppException(AppError.NotFound)
    }

    override suspend fun deleteGame(gameId: Long): AppResult<Unit> = localCall {
        if (dao.delete(gameId) == 0) throw AppException(AppError.NotFound)
    }

    override suspend fun seenCards(matchupId: Long): AppResult<List<String>> = localCall {
        dao.gamesForMatchup(matchupId)
            .map { it.toModel() }
            .seenCards()
            .take(MAX_SEEN_CARDS)
    }

    private fun MatchGameEntity.toModel() = MatchGame(
        id = id,
        deckId = deckId,
        matchupId = matchupId,
        gameNumber = gameNumber,
        result = GameResult.valueOf(result),
        playOrder = PlayOrder.valueOf(playOrder),
        seenCards = parseSeenCards(seenCards),
        playedAt = Instant.ofEpochMilli(playedAt),
    )

    private companion object {
        const val MIN_GAME_NUMBER = 1
        const val MAX_GAME_NUMBER = 3

        /** Keeps the AI request bounded when a long history has many second games. */
        const val MAX_SEEN_CARDS = 30
    }
}
