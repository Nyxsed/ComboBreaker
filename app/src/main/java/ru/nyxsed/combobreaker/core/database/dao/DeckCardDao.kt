package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardRow

@Dao
interface DeckCardDao {

    @Query(
        """
        SELECT c.*, dc.quantity AS quantity, dc.board AS board
        FROM deck_cards AS dc
        INNER JOIN cards AS c ON c.id = dc.card_id
        WHERE dc.deck_id = :deckId
        ORDER BY c.name
        """,
    )
    fun observeDeckCards(deckId: Long): Flow<List<DeckCardRow>>

    @Upsert
    suspend fun upsert(deckCards: List<DeckCardEntity>)

    @Query("DELETE FROM deck_cards WHERE deck_id = :deckId")
    suspend fun deleteAllForDeck(deckId: Long)
}
