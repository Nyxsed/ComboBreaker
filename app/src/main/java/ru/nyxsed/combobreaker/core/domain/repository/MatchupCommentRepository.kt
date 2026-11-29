package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.MatchupComment

/**
 * The player's comments about the matches of a matchup. They are deleted with their matchup; saving
 * its plan does not touch them. A text is stored trimmed and is never blank.
 */
interface MatchupCommentRepository {
    /** The oldest first; failures are delivered as [ru.nyxsed.combobreaker.core.domain.error.AppException]. */
    fun observeComments(matchupId: Long): Flow<List<MatchupComment>>

    /** Fails with `NotFound` if there is no such matchup. */
    suspend fun addComment(matchupId: Long, text: String): AppResult<Unit>

    /** Replaces the text; the date of the comment stays. */
    suspend fun updateComment(commentId: Long, text: String): AppResult<Unit>

    suspend fun deleteComment(commentId: Long): AppResult<Unit>
}
