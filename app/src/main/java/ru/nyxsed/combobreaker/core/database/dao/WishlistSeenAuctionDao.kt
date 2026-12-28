package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ru.nyxsed.combobreaker.core.database.entity.WishlistSeenAuctionEntity

@Dao
interface WishlistSeenAuctionDao {

    @Query("SELECT * FROM wishlist_seen_auctions")
    suspend fun all(): List<WishlistSeenAuctionEntity>

    @Query("DELETE FROM wishlist_seen_auctions")
    suspend fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<WishlistSeenAuctionEntity>)

    @Query("DELETE FROM wishlist_seen_auctions WHERE card_key IN (:cardKeys)")
    suspend fun deleteByCardKeys(cardKeys: List<String>)
}
