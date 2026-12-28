package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.CardPriceRangeEntity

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
}
