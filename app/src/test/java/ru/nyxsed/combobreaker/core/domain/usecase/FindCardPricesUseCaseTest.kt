package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.domain.price.CardPrices
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.PriceListing
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class FindCardPricesUseCaseTest {

    private val m20 = CardSet("m20", "Core Set 2020")

    private class FakeShop : CardPriceSource {
        override val shopName = "Fake shop"
        override fun offersPageUrl(cardName: String) = "https://shop.test/offers"
        override fun salesPageUrl(cardName: String) = "https://shop.test/sales"
        var offers: AppResult<List<PriceListing>> = AppResult.Success(emptyList())
        var sales: AppResult<SalesResult> = AppResult.Success(SalesResult(emptyList()))
        val asked = mutableListOf<String>()
        var since: LocalDate? = null

        override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> {
            asked += cardName
            return offers
        }

        override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> {
            asked += cardName
            this.since = since
            return sales
        }
    }

    private class FakeSets(var result: AppResult<List<CardSet>>) : CardSetSource {
        override suspend fun setsOf(cardName: String) = result
    }

    private val shop = FakeShop()
    private val clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC)

    private fun useCase(sets: AppResult<List<CardSet>> = AppResult.Success(listOf(m20))) =
        FindCardPricesUseCase(shop, FakeSets(sets), clock)

    private suspend fun FindCardPricesUseCase.prices(): CardPrices = this("Field of the Dead").last()

    @Test
    fun `groups offers and sales by the sets of the card`() = runTest {
        shop.offers = AppResult.Success(listOf(PriceListing(1200, "M20 NM"), PriceListing(1400, "m20"), PriceListing(2000, "FOIL m20")))
        shop.sales = AppResult.Success(SalesResult(listOf(PriceListing(700, "[M20#247]")), isIncomplete = true))

        val prices = useCase().prices()

        assertEquals("Fake shop", prices.shopName)
        val offers = (prices.offers as AppResult.Success).data
        assertEquals(listOf(2, 1), offers.groups.map { it.count })
        assertEquals(listOf(false, true), offers.groups.map { it.isFoil })
        assertEquals(1300, offers.groups.first().average)
        val sales = (prices.sales as AppResult.Success).data
        assertEquals(700, sales.groups.single().max)
        assertTrue(sales.isIncomplete)
    }

    @Test
    fun `sales are asked for the last three months`() = runTest {
        useCase().prices()

        assertEquals(LocalDate.of(2026, 9, 1), shop.since)
        assertEquals(LocalDate.of(2026, 9, 1), useCase().prices().soldSince)
    }

    @Test
    fun `the end of a month is not past the end of the shorter one`() = runTest {
        val endOfMonth = Clock.fixed(Instant.parse("2026-05-31T10:00:00Z"), ZoneOffset.UTC)

        FindCardPricesUseCase(shop, FakeSets(AppResult.Success(emptyList())), endOfMonth).invoke("Opt").last()

        assertEquals(LocalDate.of(2026, 2, 28), shop.since)
    }

    @Test
    fun `one failing part does not hide the other`() = runTest {
        shop.offers = AppResult.Failure(AppError.Network)
        shop.sales = AppResult.Success(SalesResult(listOf(PriceListing(500, "m20"))))

        val prices = useCase().prices()

        assertEquals(AppResult.Failure(AppError.Network), prices.offers)
        assertEquals(1, (prices.sales as AppResult.Success).data.listings)
    }

    @Test
    fun `without the sets of the card their codes are guessed`() = runTest {
        shop.offers = AppResult.Success(listOf(PriceListing(1200, "M20 NM")))

        val prices = useCase(AppResult.Failure(AppError.Timeout)).prices()

        assertTrue(prices.setsGuessed)
        assertEquals(CardSet("m20", "M20"), (prices.offers as AppResult.Success).data.groups.single().set)
    }

    @Test
    fun `prices come before the sets and are grouped again with them`() = runTest {
        shop.offers = AppResult.Success(listOf(PriceListing(1200, "M20 NM"), PriceListing(900, "abc")))
        val answer = CompletableDeferred<AppResult<List<CardSet>>>()
        val slow = object : CardSetSource {
            override suspend fun setsOf(cardName: String) = answer.await()
        }
        val seen = mutableListOf<CardPrices>()

        FindCardPricesUseCase(shop, slow, clock)("Field of the Dead").collect {
            seen += it
            answer.complete(AppResult.Success(listOf(m20)))
        }

        assertEquals(listOf(true, false), seen.map { it.setsPending })
        assertEquals(listOf(true, false), seen.map { it.setsGuessed })
        fun codes(prices: CardPrices) = (prices.offers as AppResult.Success).data.groups.map { it.set?.code }
        assertEquals(listOf("abc", "m20"), codes(seen[0]))
        assertEquals(listOf(null, "m20"), codes(seen[1]))
    }

    @Test
    fun `asks the shop for the name of the card as it is`() = runTest {
        useCase().prices()

        assertEquals(listOf("Field of the Dead", "Field of the Dead"), shop.asked)
    }
}
