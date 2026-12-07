package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.WishlistItemEntity

@Dao
interface WishlistDao {

    @Query("SELECT * FROM wishlist_items ORDER BY id")
    fun observeAll(): Flow<List<WishlistItemEntity>>

    /** Case-insensitive thanks to the NOCASE collation of the column. */
    @Query("SELECT * FROM wishlist_items WHERE card_name = :cardName")
    suspend fun byName(cardName: String): WishlistItemEntity?

    @Insert
    suspend fun insert(item: WishlistItemEntity): Long

    @Query("UPDATE wishlist_items SET quantity = :quantity WHERE card_name = :cardName")
    suspend fun setQuantity(cardName: String, quantity: Int)

    @Query("DELETE FROM wishlist_items WHERE card_name = :cardName")
    suspend fun delete(cardName: String)

    @Query("DELETE FROM wishlist_items")
    suspend fun deleteAll()
}
