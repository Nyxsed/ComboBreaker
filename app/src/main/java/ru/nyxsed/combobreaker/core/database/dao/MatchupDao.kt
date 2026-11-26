package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupSideboardChangeEntity
import ru.nyxsed.combobreaker.core.database.entity.SideboardChangeWithCard

@Dao
interface MatchupDao {

    @Query("SELECT * FROM matchups WHERE deck_id = :deckId ORDER BY opponent_name COLLATE NOCASE")
    fun observeMatchups(deckId: Long): Flow<List<MatchupEntity>>

    @Query("SELECT * FROM matchups WHERE id = :matchupId")
    fun observeMatchup(matchupId: Long): Flow<MatchupEntity?>

    @Insert
    suspend fun insert(matchup: MatchupEntity): Long

    @Update
    suspend fun update(matchup: MatchupEntity)

    @Query("DELETE FROM matchups WHERE id = :matchupId")
    suspend fun delete(matchupId: Long)

    @Transaction
    @Query("SELECT * FROM matchup_sideboard_changes WHERE matchup_id = :matchupId ORDER BY action, id")
    fun observeSideboardChanges(matchupId: Long): Flow<List<SideboardChangeWithCard>>

    @Upsert
    suspend fun upsertSideboardChanges(changes: List<MatchupSideboardChangeEntity>)
}
