package ru.nyxsed.combobreaker.core.model

import java.time.Instant

/** A set a card was printed in. [code] is lower case, as Scryfall writes it. */
data class CardSet(val code: String, val name: String)

/** One position found in a shop: its price in rubles and the text the seller wrote about it. */
data class PriceListing(
    val rubles: Int,
    val description: String,
    val url: String? = null,
    /** Seller name or shop name, when the shop tells it. */
    val seller: String? = null,
)

/** A live auction lot found on the shop's active auctions page. */
data class ActiveAuctionLot(
    val id: String,
    val title: String,
    val url: String,
    /** The current bid if there is one, otherwise the starting bid (or the buyout). */
    val price: Int,
    val bidCount: Int? = null,
    val buyNowPrice: Int? = null,
    val sellerName: String? = null,
    val publishedAt: Instant? = null,
    val endsAt: Instant? = null,
)

/**
 * Positions of one set and finish with their prices. [set] is `null` when the text names no set
 * of the card (or several). [average] is the mean over positions, rounded to a whole ruble.
 * [cheapestUrl] is the page of the position with the [min] price, if the shop gives one.
 */
data class PriceGroup(
    val set: CardSet?,
    val isFoil: Boolean,
    val count: Int,
    val min: Int,
    val max: Int,
    val average: Int,
    val cheapestUrl: String? = null,
)

/** The prices of one kind (offers or sales) by group, the lowest mean price first. */
data class PriceSection(
    val groups: List<PriceGroup>,
    /** How many positions the groups are made of. */
    val listings: Int,
    /** Only a part of the data could be loaded. */
    val isIncomplete: Boolean = false,
)
