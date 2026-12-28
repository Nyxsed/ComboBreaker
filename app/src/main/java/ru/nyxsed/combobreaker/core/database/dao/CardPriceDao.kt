package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.CardPriceRangeEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistPriceHistoryEntity

@Dao
interface CardPriceDao {

    @Query("SELECT * FROM card_price_ranges WHERE card_key = :cardKey")
    fun observe(cardKey: String): Flow<CardPriceRangeEntity?>

    @Query("SELECT * FROM card_price_ranges")
    fun observeAll(): Flow<List<CardPriceRangeEntity>>

    @Query("SELECT * FROM card_price_ranges")
    suspend fun getAll(): List<CardPriceRangeEntity>

    @Upsert
    suspend fun upsert(ranges: CardPriceRangeEntity)

    @Query("DELETE FROM card_price_ranges WHERE card_key = :cardKey")
    suspend fun delete(cardKey: String)

    @Query("SELECT * FROM wishlist_price_history WHERE card_key = :cardKey ORDER BY recorded_at DESC, id DESC")
    fun observeHistory(cardKey: String): Flow<List<WishlistPriceHistoryEntity>>

    @Query("SELECT * FROM wishlist_price_history WHERE card_key = :cardKey ORDER BY recorded_at DESC, id DESC")
    suspend fun history(cardKey: String): List<WishlistPriceHistoryEntity>

    @Insert
    suspend fun insertHistory(row: WishlistPriceHistoryEntity)

    /** Keeps only the newest [keep] points of the card. */
    @Query(
        "DELETE FROM wishlist_price_history WHERE card_key = :cardKey AND id NOT IN (" +
            "SELECT id FROM wishlist_price_history WHERE card_key = :cardKey " +
            "ORDER BY recorded_at DESC, id DESC LIMIT :keep)",
    )
    suspend fun trimHistory(cardKey: String, keep: Int)

    @Query("DELETE FROM wishlist_price_history WHERE card_key IN (:cardKeys)")
    suspend fun deleteHistory(cardKeys: List<String>)
}
