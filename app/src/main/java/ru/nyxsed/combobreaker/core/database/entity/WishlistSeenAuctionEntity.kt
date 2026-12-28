package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * An active auction lot already reported for a wish list card. Rows exist only while the lot is
 * active and the card is in the wish list; removing either removes the row.
 */
@Entity(
    tableName = "wishlist_seen_auctions",
    primaryKeys = ["auction_id", "card_key"],
)
data class WishlistSeenAuctionEntity(
    @ColumnInfo(name = "auction_id")
    val auctionId: String,
    @ColumnInfo(name = "card_key")
    val cardKey: String,
    @ColumnInfo(name = "seen_at")
    val seenAt: Long,
)
