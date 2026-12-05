package ru.nyxsed.combobreaker.core.domain.usecase

import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.price.ListingClassifier
import ru.nyxsed.combobreaker.core.domain.price.groupPrices
import ru.nyxsed.combobreaker.core.domain.price.priceRanges
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import javax.inject.Inject

/** How many cards of the wish list got new prices and how many could not be asked. */
data class WishlistPricesUpdate(
    val updated: Int,
    val failed: Int,
    val firstError: AppError? = null,
)

/**
 * Asks the shop what sellers ask for every card of the wish list and saves the ranges. Scryfall is
 * not asked: without the sets of the cards their codes are guessed from the sellers' texts.
 */
class RefreshWishlistPricesUseCase @Inject constructor(
    private val source: CardPriceSource,
    private val cache: CardPriceCacheRepository,
) {
    suspend operator fun invoke(cardNames: List<String>): WishlistPricesUpdate {
        var updated = 0
        var failed = 0
        var firstError: AppError? = null

        fun fail(error: AppError) {
            failed++
            if (firstError == null) firstError = error
        }

        for (name in cardNames.map { it.trim() }.filter { it.isNotEmpty() }) {
            when (val offers = source.findOffers(name)) {
                is AppResult.Failure -> fail(offers.error)
                is AppResult.Success -> {
                    val section = groupPrices(offers.data, ListingClassifier.guessing(name))
                    when (val saved = cache.saveRanges(name, section.priceRanges())) {
                        is AppResult.Success -> updated++
                        is AppResult.Failure -> fail(saved.error)
                    }
                }
            }
        }
        return WishlistPricesUpdate(updated = updated, failed = failed, firstError = firstError)
    }
}
