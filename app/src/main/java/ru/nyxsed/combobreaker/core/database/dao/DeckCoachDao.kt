package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.DeckCoachReportEntity

@Dao
interface DeckCoachDao {

    @Query("SELECT * FROM deck_coach_reports WHERE deck_id = :deckId ORDER BY created_at DESC, id DESC")
    fun observeReports(deckId: Long): Flow<List<DeckCoachReportEntity>>

    @Insert
    suspend fun insert(report: DeckCoachReportEntity): Long

    @Query("DELETE FROM deck_coach_reports WHERE id = :id")
    suspend fun delete(id: Long)
}
