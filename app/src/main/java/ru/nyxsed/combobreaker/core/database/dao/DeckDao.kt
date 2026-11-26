package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckSummaryRow

@Dao
interface DeckDao {

    @Query(
        """
        SELECT d.*, COALESCE(SUM(CASE WHEN dc.board = 'MAIN' THEN dc.quantity ELSE 0 END), 0) AS mainboard_count
        FROM decks AS d
        LEFT JOIN deck_cards AS dc ON dc.deck_id = d.id
        GROUP BY d.id
        ORDER BY d.updated_at DESC, d.id DESC
        """,
    )
    fun observeDeckSummaries(): Flow<List<DeckSummaryRow>>

    @Query("SELECT * FROM decks WHERE id = :deckId")
    fun observeDeck(deckId: Long): Flow<DeckEntity?>

    @Insert
    suspend fun insert(deck: DeckEntity): Long

    @Update
    suspend fun update(deck: DeckEntity)

    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun delete(deckId: Long)
}
