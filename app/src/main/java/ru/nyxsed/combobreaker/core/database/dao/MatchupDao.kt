package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupSideboardChangeEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupWithChanges

@Dao
interface MatchupDao {

    @Transaction
    @Query("SELECT * FROM matchups WHERE deck_id = :deckId ORDER BY opponent_name COLLATE NOCASE, id")
    fun observeDeckMatchups(deckId: Long): Flow<List<MatchupWithChanges>>

    @Transaction
    @Query("SELECT * FROM matchups WHERE id = :matchupId")
    suspend fun getWithChanges(matchupId: Long): MatchupWithChanges?

    @Insert
    suspend fun insert(matchup: MatchupEntity): Long

    @Update
    suspend fun update(matchup: MatchupEntity)

    /** Returns the number of deleted rows. Sideboard changes are removed by the cascade. */
    @Query("DELETE FROM matchups WHERE id = :matchupId")
    suspend fun delete(matchupId: Long): Int

    @Insert
    suspend fun insertSideboardChanges(changes: List<MatchupSideboardChangeEntity>)

    @Query("DELETE FROM matchup_sideboard_changes WHERE matchup_id = :matchupId")
    suspend fun deleteSideboardChanges(matchupId: Long)
}
