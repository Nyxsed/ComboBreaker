package ru.nyxsed.combobreaker.core.domain.integration

import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.ActiveAuctionLot
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.PriceListing
import java.time.LocalDate

/**
 * A shop that tells the prices of cards. Screens and use cases know only this contract; another
 * shop is another implementation. The source returns what the shop shows; the set and the finish
 * of a position are read from its text by the domain.
 */
interface CardPriceSource {
    /** Name shown to credit the source of the prices. */
    val shopName: String

    /** The page of the shop that lists what sellers ask for the card. */
    fun offersPageUrl(cardName: String): String

    /** The page of the shop that lists the finished auctions of the card. */
    fun salesPageUrl(cardName: String): String

    /** What sellers ask for the card now. */
    suspend fun findOffers(cardName: String): AppResult<List<PriceListing>>

    /** What the card was sold for at finished auctions on or after [since]. */
    suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult>

    /** Every auction lot that is open right now, or an empty list if the shop has no auctions. */
    suspend fun findActiveAuctions(): AppResult<List<ActiveAuctionLot>> = AppResult.Success(emptyList())
}

data class SalesResult(
    val sales: List<PriceListing>,
    /** The search was cut short: it hit the page limit before reaching the start date, or a later page failed. */
    val isIncomplete: Boolean = false,
)

/** The sets a card was printed in, which are the sets a seller can name. */
interface CardSetSource {
    suspend fun setsOf(cardName: String): AppResult<List<CardSet>>
}
