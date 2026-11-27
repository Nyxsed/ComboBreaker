package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckFaceRow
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

    /** Entries of the face cards of all decks, one row per section the card is in. */
    @Query(
        """
        SELECT dc.deck_id AS deck_id, c.id AS card_id, c.name AS name, dc.board AS board,
            dc.source_card_id, dc.printing_id, dc.set_code, dc.set_name, dc.collector_number,
            dc.rarity, dc.finish
        FROM decks AS d
        INNER JOIN deck_cards AS dc
            ON dc.deck_id = d.id AND (dc.card_id = d.face_card_id OR dc.card_id = d.second_face_card_id)
        INNER JOIN cards AS c ON c.id = dc.card_id
        """,
    )
    fun observeFaceRows(): Flow<List<DeckFaceRow>>

    @Query("SELECT id FROM decks WHERE face_card_id IS NULL")
    suspend fun getDeckIdsWithoutFace(): List<Long>

    @Query("UPDATE decks SET face_card_id = :faceCardId, second_face_card_id = :secondFaceCardId WHERE id = :deckId")
    suspend fun setFaceCards(deckId: Long, faceCardId: Long?, secondFaceCardId: Long?)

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
