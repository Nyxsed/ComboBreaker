package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.WishlistItemEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistSourceEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistSourceItemEntity
import java.time.Instant

@Dao
interface WishlistDao {

    @Query("SELECT * FROM wishlist_items ORDER BY id")
    fun observeAll(): Flow<List<WishlistItemEntity>>

    @Query("SELECT card_name FROM wishlist_items")
    suspend fun allCardNames(): List<String>

    /** Case-insensitive thanks to the NOCASE collation of the column. */
    @Query("SELECT EXISTS(SELECT 1 FROM wishlist_items WHERE card_name = :cardName)")
    suspend fun existsByName(cardName: String): Boolean

    @Query("SELECT * FROM wishlist_source_items ORDER BY id")
    fun observeSourceItems(): Flow<List<WishlistSourceItemEntity>>

    /** Case-insensitive thanks to the NOCASE collation of the column. */
    @Query("SELECT * FROM wishlist_items WHERE card_name = :cardName")
    suspend fun byName(cardName: String): WishlistItemEntity?

    @Insert
    suspend fun insert(item: WishlistItemEntity): Long

    @Query("UPDATE wishlist_items SET quantity = :quantity, is_manual = 1 WHERE card_name = :cardName")
    suspend fun setQuantity(cardName: String, quantity: Int)

    @Query("DELETE FROM wishlist_items WHERE card_name = :cardName")
    suspend fun delete(cardName: String)

    @Query("DELETE FROM wishlist_items")
    suspend fun deleteAll()

    /** Turns a card of a linked list into one the user changed in the app. */
    @Query("UPDATE wishlist_items SET quantity = quantity + 1, is_manual = 1 WHERE card_name = :cardName")
    suspend fun incrementManually(cardName: String)

    @Query("UPDATE wishlist_items SET quantity = :quantity, printing = :printing, is_manual = 0 WHERE card_name = :cardName")
    suspend fun updateFromSource(cardName: String, quantity: Int, printing: String?)

    @Query("DELETE FROM wishlist_items WHERE is_manual = 0")
    suspend fun deleteSourceCards()

    @Query("UPDATE wishlist_items SET is_manual = 1")
    suspend fun markAllManual()

    @Insert
    suspend fun insertSourceItem(item: WishlistSourceItemEntity)

    @Query("DELETE FROM wishlist_source_items")
    suspend fun deleteSourceItems()

    @Query("SELECT * FROM wishlist_source WHERE id = 1")
    fun observeSource(): Flow<WishlistSourceEntity?>

    @Query("SELECT * FROM wishlist_source WHERE id = 1")
    suspend fun source(): WishlistSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSource(source: WishlistSourceEntity)

    @Query("UPDATE wishlist_source SET last_attempt_at = :attemptedAt WHERE id = 1")
    suspend fun setSourceAttempt(attemptedAt: Instant)

    @Query("DELETE FROM wishlist_source")
    suspend fun deleteSource()
}
