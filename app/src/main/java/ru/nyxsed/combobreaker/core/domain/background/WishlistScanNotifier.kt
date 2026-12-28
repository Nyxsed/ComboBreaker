package ru.nyxsed.combobreaker.core.domain.background

import ru.nyxsed.combobreaker.core.model.ActiveAuctionLot

/** A wish list card reached a new lowest price. */
data class WishlistPriceDrop(
    val cardName: String,
    val oldPrice: Int,
    val newPrice: Int,
    val seller: String? = null,
    val url: String? = null,
)

/** A wish list card appeared in an active auction lot. */
data class WishlistAuctionMatch(
    val cardName: String,
    val lot: ActiveAuctionLot,
)

/** Everything worth telling the user after one wish list scan. Sent as one summary. */
data class WishlistScanNotice(
    val priceDrops: List<WishlistPriceDrop> = emptyList(),
    val auctions: List<WishlistAuctionMatch> = emptyList(),
) {
    val isEmpty: Boolean get() = priceDrops.isEmpty() && auctions.isEmpty()
}

interface WishlistScanNotifier {
    /** Does nothing if the user does not allow notifications. */
    fun notify(notice: WishlistScanNotice)
}
