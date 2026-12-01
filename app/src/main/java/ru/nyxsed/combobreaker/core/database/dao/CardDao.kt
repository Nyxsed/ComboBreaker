package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import ru.nyxsed.combobreaker.core.database.entity.CardRulingEntity
import ru.nyxsed.combobreaker.core.database.entity.CardEntity

@Dao
interface CardDao {

    /** Returns the new row id, or -1 if a card with the same name already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(card: CardEntity): Long

    @Query("SELECT * FROM cards WHERE id = :cardId")
    suspend fun getById(cardId: Long): CardEntity?

    /** Case-insensitive thanks to the NOCASE collation of the column. */
    @Query("SELECT * FROM cards WHERE name = :name")
    suspend fun getByName(name: String): CardEntity?

    /**
     * Refreshes printing-independent data from a source that provides it.
     * `null` arguments keep the stored value (a source may know only part of the data).
     */
    @Query(
        """
        UPDATE cards SET
            oracle_id = COALESCE(:oracleId, oracle_id),
            source_key = COALESCE(:sourceKey, source_key),
            mana_cost = COALESCE(:manaCost, mana_cost),
            mana_value = COALESCE(:manaValue, mana_value),
            type_line = COALESCE(:typeLine, type_line),
            oracle_text = COALESCE(:oracleText, oracle_text),
            colors = COALESCE(:colors, colors),
            color_identity = COALESCE(:colorIdentity, color_identity),
            layout = COALESCE(:layout, layout),
            power = COALESCE(:power, power),
            toughness = COALESCE(:toughness, toughness),
            legalities = COALESCE(:legalities, legalities),
            scryfall_synced_at = COALESCE(:scryfallSyncedAt, scryfall_synced_at)
        WHERE id = :cardId
        """,
    )
    suspend fun updateCardData(
        cardId: Long,
        oracleId: String?,
        sourceKey: String?,
        manaCost: String?,
        manaValue: Double?,
        typeLine: String?,
        oracleText: String?,
        colors: String?,
        colorIdentity: String?,
        layout: String?,
        power: String?,
        toughness: String?,
        legalities: String?,
        scryfallSyncedAt: Instant?,
    )

    @Query(
        """
        SELECT DISTINCT c.* FROM cards AS c
        INNER JOIN deck_cards AS dc ON dc.card_id = c.id
        WHERE dc.board != 'TOKENS'
        ORDER BY c.name COLLATE NOCASE
        """,
    )
    suspend fun getCardsInDecks(): List<CardEntity>

    @Query("SELECT * FROM card_rulings WHERE card_id = :cardId ORDER BY published_at DESC, id")
    fun observeRulings(cardId: Long): Flow<List<CardRulingEntity>>

    @Query("DELETE FROM card_rulings WHERE card_id = :cardId")
    suspend fun deleteRulings(cardId: Long)

    @Insert
    suspend fun insertRulings(rulings: List<CardRulingEntity>)

    @Query("UPDATE cards SET rulings_synced_at = :syncedAt WHERE id = :cardId")
    suspend fun setRulingsSynced(cardId: Long, syncedAt: Instant)

    @Query("DELETE FROM cards WHERE id = :cardId")
    suspend fun delete(cardId: Long)
}
