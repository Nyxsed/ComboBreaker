package ru.nyxsed.combobreaker.core.domain.price

import ru.nyxsed.combobreaker.core.model.PriceGroup
import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.core.model.PriceSection
import kotlin.math.roundToInt

/**
 * Groups positions by set and finish and gives each group its lowest, highest and mean price. A
 * position counts once, whatever its quantity. Groups go from the lowest mean price to the
 * highest; positions without a positive price are ignored.
 */
fun groupPrices(listings: List<PriceListing>, classifier: ListingClassifier, isIncomplete: Boolean = false): PriceSection {
    val priced = listings.filter { it.rubles > 0 }
    val groups = priced
        .groupBy { classifier.classify(it.description).let { kind -> kind.set?.code to kind.isFoil } }
        .map { (_, members) ->
            val kind = classifier.classify(members.first().description)
            val prices = members.map { it.rubles }
            PriceGroup(
                set = kind.set,
                isFoil = kind.isFoil,
                count = prices.size,
                min = prices.min(),
                max = prices.max(),
                average = prices.average().roundToInt(),
                cheapestUrl = members.minBy { it.rubles }.url,
            )
        }
        .sortedWith(compareBy<PriceGroup> { it.average }.thenBy { it.min }.thenBy { it.set?.code })
    return PriceSection(groups, priced.size, isIncomplete)
}
