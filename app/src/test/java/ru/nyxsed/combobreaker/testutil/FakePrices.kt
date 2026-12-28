package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceInfo
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.PriceListing
import java.time.Instant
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

/** A price cache in memory, with the order of the saves kept for checks. */
class FakeCardPriceCache(initial: Map<String, CardPriceRanges> = emptyMap()) : CardPriceCacheRepository {

    private val ranges = mutableMapOf<String, MutableStateFlow<CardPriceRanges?>>()
    val saved = mutableListOf<Pair<String, CardPriceRanges?>>()
    var savedSource: String? = null
    var priceInfo: Map<String, CardPriceInfo> = emptyMap()

    init {
        initial.forEach { (name, value) -> flow(name).value = value }
    }

    override fun observeRanges(cardName: String): Flow<CardPriceRanges?> = flow(cardName)

    override fun observeAllRanges(): Flow<Map<String, CardPriceRanges>> = flowOf(emptyMap())

    override suspend fun info(): AppResult<Map<String, CardPriceInfo>> = AppResult.Success(priceInfo)

    override suspend fun saveRanges(cardName: String, ranges: CardPriceRanges?, source: String?): AppResult<Unit> {
        saved += cardName to ranges
        savedSource = source
        flow(cardName).value = ranges
        return AppResult.Success(Unit)
    }

    private fun flow(cardName: String): MutableStateFlow<CardPriceRanges?> =
        ranges.getOrPut(CardNames.identityKey(cardName)) { MutableStateFlow(null) }
}
