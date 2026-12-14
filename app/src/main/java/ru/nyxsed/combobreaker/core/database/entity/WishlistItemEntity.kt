package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A card of the wish list. The id keeps the order in which the cards were added; the name is
 * unique (case-insensitive), so adding the same card again raises the quantity instead of
 * making a second row.
 */
@Entity(
    tableName = "wishlist_items",
    indices = [Index(value = ["card_name"], unique = true)],
)
data class WishlistItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "card_name", collate = ColumnInfo.NOCASE)
    val cardName: String,
    val quantity: Int,
    val printing: String? = null,
    /** `1` for a card added in the app, `0` for a card kept in step with a linked Moxfield wish list. */
    @ColumnInfo(name = "is_manual", defaultValue = "1")
    val isManual: Boolean = true,
)
