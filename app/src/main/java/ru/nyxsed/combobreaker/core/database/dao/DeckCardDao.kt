package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardRow
import ru.nyxsed.combobreaker.core.database.entity.DecklistRow
import ru.nyxsed.combobreaker.core.model.DeckBoard

@Dao
interface DeckCardDao {

    @Query(
        """
        SELECT c.*, dc.quantity AS quantity, dc.board AS board,
            dc.source_card_id, dc.printing_id, dc.set_code, dc.set_name, dc.collector_number,
            dc.rarity, dc.finish, dc.flavor_text, dc.is_protected
        FROM deck_cards AS dc
        INNER JOIN cards AS c ON c.id = dc.card_id
        WHERE dc.deck_id = :deckId
        ORDER BY c.name COLLATE NOCASE
        """,
    )
    fun observeDeckCards(deckId: Long): Flow<List<DeckCardRow>>

    @Query(
        """
        SELECT c.*, dc.quantity AS quantity, dc.board AS board,
            dc.source_card_id, dc.printing_id, dc.set_code, dc.set_name, dc.collector_number,
            dc.rarity, dc.finish, dc.flavor_text, dc.is_protected
        FROM deck_cards AS dc
        INNER JOIN cards AS c ON c.id = dc.card_id
        WHERE dc.deck_id = :deckId
        """,
    )
    suspend fun getDeckCards(deckId: Long): List<DeckCardRow>

    /** All decks with their cards of [boards], in one query, i.e. one consistent snapshot. */
    @Query(
        """
        SELECT d.id AS deck_id, d.name AS deck_name, d.format AS deck_format,
            c.*, dc.quantity AS quantity, dc.board AS board,
            dc.source_card_id, dc.printing_id, dc.set_code, dc.set_name, dc.collector_number,
            dc.rarity, dc.finish, dc.flavor_text
        FROM decks AS d
        LEFT JOIN deck_cards AS dc ON dc.deck_id = d.id AND dc.board IN (:boards)
        LEFT JOIN cards AS c ON c.id = dc.card_id
        ORDER BY d.id, c.name COLLATE NOCASE, dc.board
        """,
    )
    fun observeDecklistRows(boards: Set<DeckBoard>): Flow<List<DecklistRow>>

    @Upsert
    suspend fun upsert(deckCards: List<DeckCardEntity>)

    @Query("DELETE FROM deck_cards WHERE deck_id = :deckId AND board IN (:boards)")
    suspend fun deleteBoards(deckId: Long, boards: Collection<DeckBoard>)
}
