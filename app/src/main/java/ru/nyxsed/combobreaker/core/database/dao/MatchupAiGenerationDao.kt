package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.MatchupAiGenerationEntity

@Dao
interface MatchupAiGenerationDao {

    @Query(
        """
        SELECT g.* FROM matchup_ai_generations AS g
        INNER JOIN matchups AS m ON m.id = g.matchup_id
        WHERE m.deck_id = :deckId AND g.is_active = 1
        """,
    )
    fun observeDeckActive(deckId: Long): Flow<List<MatchupAiGenerationEntity>>

    @Query("SELECT * FROM matchup_ai_generations WHERE matchup_id = :matchupId ORDER BY id DESC")
    fun observeMatchupGenerations(matchupId: Long): Flow<List<MatchupAiGenerationEntity>>

    @Query("SELECT * FROM matchup_ai_generations WHERE matchup_id = :matchupId ORDER BY id DESC")
    suspend fun generations(matchupId: Long): List<MatchupAiGenerationEntity>

    @Query("SELECT * FROM matchup_ai_generations WHERE id = :id")
    suspend fun get(id: Long): MatchupAiGenerationEntity?

    @Insert
    suspend fun insert(generation: MatchupAiGenerationEntity): Long

    @Insert
    suspend fun insertAll(generations: List<MatchupAiGenerationEntity>)

    @Update
    suspend fun update(generation: MatchupAiGenerationEntity)

    @Query("UPDATE matchup_ai_generations SET is_active = 0 WHERE matchup_id = :matchupId")
    suspend fun deactivateAll(matchupId: Long)

    @Query("UPDATE matchup_ai_generations SET is_active = 1 WHERE id = :id")
    suspend fun activate(id: Long)

    @Query("DELETE FROM matchup_ai_generations WHERE id = :id")
    suspend fun delete(id: Long)
}
