package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceHistoryPoint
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
    private val histories = mutableMapOf<String, MutableStateFlow<List<CardPriceHistoryPoint>>>()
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
        if (ranges != null) {
            val point = CardPriceHistoryPoint(TestData.CLOCK.instant(), ranges, source)
            historyFlow(cardName).update { (listOf(point) + it).take(100) }
        }
        return AppResult.Success(Unit)
    }

    override fun observeHistory(cardName: String): Flow<List<CardPriceHistoryPoint>> = historyFlow(cardName)

    override suspend fun history(cardName: String): AppResult<List<CardPriceHistoryPoint>> =
        AppResult.Success(historyFlow(cardName).value)

    /** Adds an earlier saved point so a test can set the price history before a refresh. */
    fun seedHistory(cardName: String, points: List<CardPriceHistoryPoint>) {
        historyFlow(cardName).value = points
    }

    private fun flow(cardName: String): MutableStateFlow<CardPriceRanges?> =
        ranges.getOrPut(CardNames.identityKey(cardName)) { MutableStateFlow(null) }

    private fun historyFlow(cardName: String): MutableStateFlow<List<CardPriceHistoryPoint>> =
        histories.getOrPut(CardNames.identityKey(cardName)) { MutableStateFlow(emptyList()) }
}
