package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.MatchupCommentEntity
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MatchupCommentRepository
import ru.nyxsed.combobreaker.core.model.MatchupComment
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** [MatchupCommentRepository] working only with the local Room database. */
class OfflineMatchupCommentRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
    private val clock: Clock,
) : MatchupCommentRepository {

    private val dao = db.matchupCommentDao()

    override fun observeComments(matchupId: Long): Flow<List<MatchupComment>> =
        dao.observe(matchupId)
            .map { rows ->
                rows.map { MatchupComment(it.id, it.matchupId, it.text, Instant.ofEpochMilli(it.createdAt)) }
            }
            .mapLocalErrors()

    override suspend fun addComment(matchupId: Long, text: String): AppResult<Unit> = localCall {
        val stored = cleaned(text)
        db.withTransaction {
            db.matchupDao().getWithChanges(matchupId) ?: throw AppException(AppError.NotFound)
            dao.insert(MatchupCommentEntity(matchupId = matchupId, text = stored, createdAt = clock.millis()))
            Unit
        }
    }

    override suspend fun updateComment(commentId: Long, text: String): AppResult<Unit> = localCall {
        if (dao.updateText(commentId, cleaned(text)) == 0) throw AppException(AppError.NotFound)
    }

    override suspend fun deleteComment(commentId: Long): AppResult<Unit> = localCall {
        if (dao.delete(commentId) == 0) throw AppException(AppError.NotFound)
    }

    private fun cleaned(text: String): String =
        text.trim().ifEmpty { throw AppException(AppError.InvalidData) }
}
