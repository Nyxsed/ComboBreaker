package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.MatchupCommentEntity

@Dao
interface MatchupCommentDao {

    @Query("SELECT * FROM matchup_comments WHERE matchup_id = :matchupId ORDER BY created_at, id")
    fun observe(matchupId: Long): Flow<List<MatchupCommentEntity>>

    @Insert
    suspend fun insert(comment: MatchupCommentEntity): Long

    /** Returns the number of changed rows. */
    @Query("UPDATE matchup_comments SET text = :text WHERE id = :commentId")
    suspend fun updateText(commentId: Long, text: String): Int

    /** Returns the number of deleted rows. */
    @Query("DELETE FROM matchup_comments WHERE id = :commentId")
    suspend fun delete(commentId: Long): Int
}
