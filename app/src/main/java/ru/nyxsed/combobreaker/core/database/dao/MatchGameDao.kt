package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.MatchGameEntity

@Dao
interface MatchGameDao {

    /** Newest first. */
    @Query("SELECT * FROM match_games WHERE matchup_id = :matchupId ORDER BY played_at DESC, id DESC")
    fun observeForMatchup(matchupId: Long): Flow<List<MatchGameEntity>>

    @Query(
        "SELECT seen_cards FROM match_games WHERE matchup_id = :matchupId AND game_number = 2 " +
            "ORDER BY played_at DESC, id DESC",
    )
    suspend fun seenCardsInGame2(matchupId: Long): List<String>

    @Query("SELECT COUNT(*) FROM match_games WHERE matchup_id = :matchupId")
    suspend fun countForMatchup(matchupId: Long): Int

    @Insert
    suspend fun insert(game: MatchGameEntity): Long

    /** Returns the number of deleted rows. */
    @Query("DELETE FROM match_games WHERE id = :id")
    suspend fun delete(id: Long): Int
}
