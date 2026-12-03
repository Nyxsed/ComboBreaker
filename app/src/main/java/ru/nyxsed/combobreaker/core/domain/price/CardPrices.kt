package ru.nyxsed.combobreaker.core.domain.price

import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.PriceSection
import java.time.LocalDate

/** Prices of a card in one shop. The two sections can fail independently. */
data class CardPrices(
    val shopName: String,
    /** What sellers ask now. */
    val offers: AppResult<PriceSection>,
    /** What was paid at finished auctions since [soldSince]. */
    val sales: AppResult<PriceSection>,
    val soldSince: LocalDate,
    /** The shop's own lists of the card, for reading in a browser. */
    val offersUrl: String,
    val salesUrl: String,
    /** The sets of the card are not known, so set codes were read by their shape. */
    val setsGuessed: Boolean = false,
    /** The sets are still being loaded: the prices will be grouped again. */
    val setsPending: Boolean = false,
)
