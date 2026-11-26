package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardRow
import ru.nyxsed.combobreaker.core.model.DeckBoard

@Dao
interface DeckCardDao {

    @Query(
        """
        SELECT c.*, dc.quantity AS quantity, dc.board AS board,
            dc.source_card_id, dc.printing_id, dc.set_code, dc.set_name, dc.collector_number,
            dc.rarity, dc.finish
        FROM deck_cards AS dc
        INNER JOIN cards AS c ON c.id = dc.card_id
        WHERE dc.deck_id = :deckId
        ORDER BY c.name COLLATE NOCASE
        """,
    )
    fun observeDeckCards(deckId: Long): Flow<List<DeckCardRow>>

    @Upsert
    suspend fun upsert(deckCards: List<DeckCardEntity>)

    @Query("DELETE FROM deck_cards WHERE deck_id = :deckId AND board IN (:boards)")
    suspend fun deleteBoards(deckId: Long, boards: Collection<DeckBoard>)
}
