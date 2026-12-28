package ru.nyxsed.combobreaker.core.domain.usecase

import ru.nyxsed.combobreaker.core.domain.background.WishlistPriceDrop
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.price.ListingClassifier
import ru.nyxsed.combobreaker.core.domain.price.cheapestOffer
import ru.nyxsed.combobreaker.core.domain.price.groupPrices
import ru.nyxsed.combobreaker.core.domain.price.lowestPrice
import ru.nyxsed.combobreaker.core.domain.price.priceRanges
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import javax.inject.Inject

/** How many cards of the wish list got new prices, how many could not be asked, and what fell. */
data class WishlistPricesUpdate(
    val updated: Int,
    val failed: Int,
    val firstError: AppError? = null,
    val retryError: AppError? = null,
    val priceDrops: List<WishlistPriceDrop> = emptyList(),
)

/**
 * Asks the shop what sellers ask for every card of the wish list and saves the ranges. Scryfall is
 * not asked: without the sets of the cards their codes are guessed from the sellers' texts.
 *
 * Saved ranges of wish list cards also go to their price history. The returned [WishlistPricesUpdate.priceDrops]
 * names the cards whose cheapest seller position of any printing became lower than every position
 * saved before; the caller decides whether to notify about them.
 */
class RefreshWishlistPricesUseCase @Inject constructor(
    private val source: CardPriceSource,
    private val cache: CardPriceCacheRepository,
) {
    /** The name of the shop the prices come from, kept with the saved ranges. */
    val sourceName: String get() = source.shopName

    suspend operator fun invoke(cardNames: List<String>): WishlistPricesUpdate {
        var updated = 0
        var failed = 0
        var firstError: AppError? = null
        var retryError: AppError? = null
        val drops = mutableListOf<WishlistPriceDrop>()

        fun fail(error: AppError) {
            failed++
            if (firstError == null) firstError = error
            if (error is AppError.RateLimited || error == AppError.Network || error == AppError.Timeout) {
                retryError = error
            }
        }

        for (name in cardNames.map { it.trim() }.filter { it.isNotEmpty() }) {
            when (val offers = source.findOffers(name)) {
                is AppResult.Failure -> {
                    fail(offers.error)
                    // A limit stops the whole run: asking more cards only makes it worse.
                    if (offers.error is AppError.RateLimited) break
                }
                is AppResult.Success -> {
                    val section = groupPrices(offers.data, ListingClassifier.guessing(name))
                    val best = offers.data.cheapestOffer()
                    val ranges = section.priceRanges()?.copy(bestOffer = best)
                    val lowestBefore = lowestTracked(name)
                    when (val saved = cache.saveRanges(name, ranges, source.shopName)) {
                        is AppResult.Success -> {
                            updated++
                            val lowestNow = ranges?.lowestPrice()
                            if (lowestBefore != null && lowestNow != null && lowestNow < lowestBefore) {
                                drops += WishlistPriceDrop(
                                    cardName = name,
                                    oldPrice = lowestBefore,
                                    newPrice = lowestNow,
                                    seller = best?.seller,
                                    url = best?.url,
                                )
                            }
                        }
                        is AppResult.Failure -> fail(saved.error)
                    }
                }
            }
        }
        return WishlistPricesUpdate(updated, failed, firstError, retryError, drops)
    }

    /** Lowest cheapest position across the already saved history; `null` when there is none yet. */
    private suspend fun lowestTracked(cardName: String): Int? {
        val history = (cache.history(cardName) as? AppResult.Success)?.data ?: return null
        return history.mapNotNull { it.ranges.lowestPrice() }.minOrNull()
    }
}
