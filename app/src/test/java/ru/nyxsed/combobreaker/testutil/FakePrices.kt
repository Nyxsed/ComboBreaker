package ru.nyxsed.combobreaker.testutil

import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.PriceListing
import java.time.LocalDate

/** A shop that knows no offers and no sales; it never touches the network. */
object NoShop : CardPriceSource {
    override val shopName = "No shop"
    override fun offersPageUrl(cardName: String) = "https://shop.test/offers"
    override fun salesPageUrl(cardName: String) = "https://shop.test/sales"
    override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> = AppResult.Success(emptyList())
    override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> =
        AppResult.Success(SalesResult(emptyList()))
}

/** Sets of every card: one. */
object NoSets : CardSetSource {
    override suspend fun setsOf(cardName: String): AppResult<List<CardSet>> =
        AppResult.Success(listOf(CardSet("m20", "Core Set 2020")))
}
