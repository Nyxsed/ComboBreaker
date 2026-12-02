package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.map
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.domain.price.ListingClassifier
import ru.nyxsed.combobreaker.core.domain.price.groupPrices
import ru.nyxsed.combobreaker.core.domain.price.CardPrices
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * Looks the card up in the shop: what sellers ask now and what it was sold for at auctions in the
 * last [SALES_MONTHS] months, each grouped by set and finish. The sets of the card are needed to
 * read the sets out of the shop's texts; if they cannot be loaded, codes are guessed by their shape.
 */
class FindCardPricesUseCase @Inject constructor(
    private val source: CardPriceSource,
    private val sets: CardSetSource,
    private val clock: Clock,
) {
    suspend operator fun invoke(cardName: String): AppResult<CardPrices> = coroutineScope {
        val since = LocalDate.now(clock).minusMonths(SALES_MONTHS)
        val offers = async { source.findOffers(cardName) }
        val sales = async { source.findSales(cardName, since) }
        val setsResult = sets.setsOf(cardName)
        val classifier = when (setsResult) {
            is AppResult.Success -> ListingClassifier(setsResult.data)
            is AppResult.Failure -> ListingClassifier.guessing(cardName)
        }
        AppResult.Success(
            CardPrices(
                shopName = source.shopName,
                offers = offers.await().map { groupPrices(it, classifier) },
                sales = sales.await().map { groupPrices(it.sales, classifier, it.isIncomplete) },
                soldSince = since,
                offersUrl = source.offersPageUrl(cardName),
                salesUrl = source.salesPageUrl(cardName),
                setsGuessed = setsResult is AppResult.Failure,
            ),
        )
    }

    companion object {
        const val SALES_MONTHS = 3L
    }
}
