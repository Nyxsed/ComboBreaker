package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
 * read the sets out of the shop's texts. The prices do not wait for them: if they are not there
 * yet, the codes are guessed by their shape and the prices are grouped again once the sets come.
 * If the sets cannot be loaded, the guess stays.
 */
class FindCardPricesUseCase @Inject constructor(
    private val source: CardPriceSource,
    private val sets: CardSetSource,
    private val clock: Clock,
) {
    operator fun invoke(cardName: String): Flow<CardPrices> = flow {
        coroutineScope {
            val since = LocalDate.now(clock).minusMonths(SALES_MONTHS)
            val setsRequest = async { sets.setsOf(cardName) }
            val offersRequest = async { source.findOffers(cardName) }
            val salesRequest = async { source.findSales(cardName, since) }
            val offers = offersRequest.await()
            val sales = salesRequest.await()

            fun prices(classifier: ListingClassifier, guessed: Boolean, pending: Boolean) = CardPrices(
                shopName = source.shopName,
                offers = offers.map { groupPrices(it, classifier) },
                sales = sales.map { groupPrices(it.sales, classifier, it.isIncomplete) },
                soldSince = since,
                offersUrl = source.offersPageUrl(cardName),
                salesUrl = source.salesPageUrl(cardName),
                setsGuessed = guessed,
                setsPending = pending,
            )

            if (!setsRequest.isCompleted) {
                emit(prices(ListingClassifier.guessing(cardName), guessed = true, pending = true))
            }
            emit(
                when (val result = setsRequest.await()) {
                    is AppResult.Success -> prices(ListingClassifier(result.data), guessed = false, pending = false)
                    is AppResult.Failure -> prices(ListingClassifier.guessing(cardName), guessed = true, pending = false)
                },
            )
        }
    }

    companion object {
        const val SALES_MONTHS = 3L
    }
}
