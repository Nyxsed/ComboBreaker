package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * The Moxfield wish list the local shopping list is linked to. There is at most one row.
 *
 * The table is deliberately separate from [WishlistItemEntity]: the source link is not a card,
 * and it must survive clearing or replacing the cards.
 */
@Entity(tableName = "wishlist_source")
data class WishlistSourceEntity(
    @PrimaryKey
    val id: Int = SINGLE,
    @ColumnInfo(name = "public_id")
    val publicId: String,
    val url: String,
    val name: String? = null,
    @ColumnInfo(name = "external_updated_at")
    val externalUpdatedAt: Instant? = null,
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Instant,
    /** Set on every read attempt, so a failed one also waits before the next automatic try. */
    @ColumnInfo(name = "last_attempt_at")
    val lastAttemptAt: Instant? = null,
) {
    companion object {
        const val SINGLE = 1
    }
}
