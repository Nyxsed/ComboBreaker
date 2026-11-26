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
        SELECT d.*,
            COALESCE(SUM(CASE WHEN dc.board IN ('MAIN', 'COMMANDER') THEN dc.quantity ELSE 0 END), 0) AS deck_card_count,
            COALESCE(SUM(CASE WHEN dc.board = 'SIDEBOARD' THEN dc.quantity ELSE 0 END), 0) AS sideboard_count,
            (
                SELECT GROUP_CONCAT(c.name, char(10))
                FROM deck_cards AS cdc
                INNER JOIN cards AS c ON c.id = cdc.card_id
                WHERE cdc.deck_id = d.id AND cdc.board = 'COMMANDER'
            ) AS commander_names
        FROM decks AS d
        LEFT JOIN deck_cards AS dc ON dc.deck_id = d.id
        GROUP BY d.id
        ORDER BY d.is_active DESC, d.updated_at DESC, d.id DESC
        """,
    )
    fun observeDeckSummaries(): Flow<List<DeckSummaryRow>>

    @Query("SELECT * FROM decks WHERE is_active = 1 LIMIT 1")
    fun observeActiveDeck(): Flow<DeckEntity?>

    @Query("SELECT * FROM decks WHERE id = :deckId")
    fun observeDeck(deckId: Long): Flow<DeckEntity?>

    @Query("SELECT * FROM decks WHERE id = :deckId")
    suspend fun getDeck(deckId: Long): DeckEntity?

    @Insert
    suspend fun insert(deck: DeckEntity): Long

    @Update
    suspend fun update(deck: DeckEntity)

    /** Returns the number of deleted rows. */
    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun delete(deckId: Long): Int

    /** Activates one deck and deactivates all others in a single statement. */
    @Query("UPDATE decks SET is_active = (id = :deckId)")
    suspend fun setActive(deckId: Long)

    /** Returns the number of updated rows. */
    @Query("UPDATE decks SET notes = :notes WHERE id = :deckId")
    suspend fun updateNotes(deckId: Long, notes: String?): Int
}
