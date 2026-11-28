package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.data.mapper.toModel
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupSideboardChangeEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupWithChanges
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import java.time.Clock
import javax.inject.Inject

/** [MatchupRepository] working only with the local Room database. */
class OfflineMatchupRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
    private val clock: Clock,
) : MatchupRepository {

    private val dao = db.matchupDao()

    override fun observeDeckMatchups(deckId: Long): Flow<List<MatchupPlan>> =
        dao.observeDeckMatchups(deckId)
            .map { rows -> rows.map { it.toModel() } }
            .mapLocalErrors()

    override suspend fun getMatchup(matchupId: Long): AppResult<MatchupPlan> =
        localCall { requireMatchup(matchupId).toModel() }

    override suspend fun createMatchup(content: MatchupContent): AppResult<Long> = localCall {
        db.withTransaction {
            db.deckDao().getDeck(content.deckId) ?: throw AppException(AppError.NotFound)
            val now = clock.instant()
            val id = dao.insert(
                MatchupEntity(
                    deckId = content.deckId,
                    opponentName = content.opponentName,
                    format = content.format,
                    notes = content.notes,
                    notesOnTheDraw = content.notesOnTheDraw,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            insertEntries(id, content.entries)
            id
        }
    }

    override suspend fun updateMatchup(matchupId: Long, content: MatchupContent): AppResult<Unit> = localCall {
        db.withTransaction {
            val existing = requireMatchup(matchupId).matchup
            if (existing.deckId != content.deckId) throw AppException(AppError.NotFound)
            dao.update(
                existing.copy(
                    opponentName = content.opponentName,
                    format = content.format,
                    notes = content.notes,
                    notesOnTheDraw = content.notesOnTheDraw,
                    updatedAt = clock.instant(),
                ),
            )
            dao.deleteSideboardChanges(matchupId)
            insertEntries(matchupId, content.entries)
        }
    }

    override suspend fun copyMatchup(matchupId: Long, newOpponentName: String): AppResult<Long> = localCall {
        db.withTransaction {
            val source = requireMatchup(matchupId)
            val now = clock.instant()
            val id = dao.insert(
                source.matchup.copy(id = 0, opponentName = newOpponentName, createdAt = now, updatedAt = now),
            )
            // The plan is copied as it is, including entries that no longer fit the deck.
            dao.insertSideboardChanges(source.changes.map { it.change.copy(id = 0, matchupId = id) })
            id
        }
    }

    override suspend fun deleteMatchup(matchupId: Long): AppResult<Unit> = localCall {
        if (dao.delete(matchupId) == 0) throw AppException(AppError.NotFound)
    }

    private suspend fun requireMatchup(matchupId: Long): MatchupWithChanges =
        dao.getWithChanges(matchupId) ?: throw AppException(AppError.NotFound)

    private suspend fun insertEntries(matchupId: Long, entries: List<SideboardEntry>) {
        dao.insertSideboardChanges(
            entries.map {
                MatchupSideboardChangeEntity(
                    matchupId = matchupId,
                    cardId = it.cardId,
                    action = it.action,
                    quantity = it.quantity,
                    playOrder = it.playOrder,
                )
            },
        )
    }
}
