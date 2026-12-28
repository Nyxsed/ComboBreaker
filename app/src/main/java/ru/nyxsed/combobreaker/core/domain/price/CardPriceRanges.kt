package ru.nyxsed.combobreaker.core.domain.price

import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.core.model.PriceSection

/** The lowest and the highest mean price of the printings of one finish. */
data class PriceRange(val min: Int, val max: Int)

/** The cheapest seller's position for the card, across all its printings and finishes. */
data class CardPriceOffer(val price: Int, val seller: String? = null, val url: String? = null)

/**
 * How far the mean price of a card goes across its printings, for the two finishes separately.
 * A finish the card has no positions for has no range. [bestOffer] is the cheapest single
 * seller's position of any printing: the price the wish list watches for new lows.
 */
data class CardPriceRanges(
    val nonfoil: PriceRange?,
    val foil: PriceRange?,
    val bestOffer: CardPriceOffer? = null,
)

/**
 * The ranges of the mean prices of this section, by finish; `null` when the section has no
 * positions, so there is nothing to show. Every group is one printing and finish, as the sellers
 * described it; the auctions are a section of their own and never get here.
 */
/** The cheapest single seller's position across all printings and finishes. */
fun List<PriceListing>.cheapestOffer(): CardPriceOffer? =
    filter { it.rubles > 0 }
        .minByOrNull { it.rubles }
        ?.let { CardPriceOffer(it.rubles, it.seller, it.url) }

fun PriceSection.priceRanges(): CardPriceRanges? {
    if (groups.isEmpty()) return null
    fun range(foil: Boolean): PriceRange? =
        groups.filter { it.isFoil == foil }
            .map { it.average }
            .takeIf { it.isNotEmpty() }
            ?.let { PriceRange(min = it.min(), max = it.max()) }
    return CardPriceRanges(nonfoil = range(foil = false), foil = range(foil = true))
}
