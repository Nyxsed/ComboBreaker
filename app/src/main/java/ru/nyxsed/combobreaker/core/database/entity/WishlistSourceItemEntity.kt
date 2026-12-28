package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The cards of the linked Moxfield wish list as they were last read. The local wish list is
 * compared with this snapshot to show what was added or removed in the app.
 */
@Entity(
    tableName = "wishlist_source_items",
    indices = [Index(value = ["card_name"], unique = true)],
)
data class WishlistSourceItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "card_name", collate = ColumnInfo.NOCASE)
    val cardName: String,
    val quantity: Int,
)
