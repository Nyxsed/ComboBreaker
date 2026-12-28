package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * One saved price range of a wish list card at a point in time. Rows exist only for cards of the
 * wish list and are removed when the card leaves it. The key is the normalized card name.
 */
@Entity(
    tableName = "wishlist_price_history",
    indices = [Index(value = ["card_key", "recorded_at"])],
)
data class WishlistPriceHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "card_key")
    val cardKey: String,
    @ColumnInfo(name = "recorded_at")
    val recordedAt: Instant,
    @ColumnInfo(name = "nonfoil_min")
    val nonfoilMin: Int?,
    @ColumnInfo(name = "nonfoil_max")
    val nonfoilMax: Int?,
    @ColumnInfo(name = "foil_min")
    val foilMin: Int?,
    @ColumnInfo(name = "foil_max")
    val foilMax: Int?,
    val source: String?,
    /** Cheapest single position of any printing and finish, and where it is. */
    @ColumnInfo(name = "best_price")
    val bestPrice: Int? = null,
    @ColumnInfo(name = "best_seller")
    val bestSeller: String? = null,
    @ColumnInfo(name = "best_url")
    val bestUrl: String? = null,
)
