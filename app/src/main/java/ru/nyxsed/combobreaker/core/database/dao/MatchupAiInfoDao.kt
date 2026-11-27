package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.MatchupAiInfoEntity

@Dao
interface MatchupAiInfoDao {

    @Query(
        """
        SELECT a.* FROM matchup_ai_info AS a
        INNER JOIN matchups AS m ON m.id = a.matchup_id
        WHERE m.deck_id = :deckId
        """,
    )
    fun observeDeckInfo(deckId: Long): Flow<List<MatchupAiInfoEntity>>

    @Upsert
    suspend fun upsert(info: MatchupAiInfoEntity)
}
