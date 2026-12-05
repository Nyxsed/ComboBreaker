package ru.nyxsed.combobreaker.core.domain.price

import ru.nyxsed.combobreaker.core.model.PriceSection

/** The lowest and the highest mean price of the printings of one finish. */
data class PriceRange(val min: Int, val max: Int)

/**
 * How far the mean price of a card goes across its printings, for the two finishes separately.
 * A finish the card has no positions for has no range.
 */
data class CardPriceRanges(val nonfoil: PriceRange?, val foil: PriceRange?)

/**
 * The ranges of the mean prices of this section, by finish; `null` when the section has no
 * positions, so there is nothing to show. Every group is one printing and finish, as the sellers
 * described it; the auctions are a section of their own and never get here.
 */
fun PriceSection.priceRanges(): CardPriceRanges? {
    if (groups.isEmpty()) return null
    fun range(foil: Boolean): PriceRange? =
        groups.filter { it.isFoil == foil }
            .map { it.average }
            .takeIf { it.isNotEmpty() }
            ?.let { PriceRange(min = it.min(), max = it.max()) }
    return CardPriceRanges(nonfoil = range(foil = false), foil = range(foil = true))
}
