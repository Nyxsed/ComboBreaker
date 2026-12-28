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

    @Query("SELECT * FROM match_games WHERE matchup_id = :matchupId ORDER BY played_at DESC, id DESC")
    suspend fun gamesForMatchup(matchupId: Long): List<MatchGameEntity>

    @Query("SELECT COUNT(*) FROM match_games WHERE matchup_id = :matchupId")
    suspend fun countForMatchup(matchupId: Long): Int

    @Insert
    suspend fun insert(game: MatchGameEntity): Long

    /** Returns the number of changed rows. */
    @Query(
        "UPDATE match_games SET result = :result, play_order = :playOrder, " +
            "seen_cards = :seenCards WHERE id = :id AND deck_id = :deckId AND matchup_id = :matchupId",
    )
    suspend fun update(
        id: Long,
        deckId: Long,
        matchupId: Long,
        result: String,
        playOrder: String,
        seenCards: String,
    ): Int

    /** Returns the number of deleted rows. */
    @Query("DELETE FROM match_games WHERE id = :id")
    suspend fun delete(id: Long): Int
}
