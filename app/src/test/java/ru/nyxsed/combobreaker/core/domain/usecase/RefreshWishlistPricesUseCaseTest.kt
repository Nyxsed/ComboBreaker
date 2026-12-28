package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.background.WishlistPriceDrop
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceHistoryPoint
import ru.nyxsed.combobreaker.core.domain.price.CardPriceOffer
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.price.PriceRange
import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.testutil.FakeCardPriceCache
import ru.nyxsed.combobreaker.testutil.FakeSettingsDataSource
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.LocalDate

class RefreshWishlistPricesUseCaseTest {

    private class FakeShop : CardPriceSource {
        override val shopName = "Shop"
        override fun offersPageUrl(cardName: String) = "https://shop.test/offers"
        override fun salesPageUrl(cardName: String) = "https://shop.test/sales"
        val offers = mutableMapOf<String, AppResult<List<PriceListing>>>()
        val offered = mutableListOf<String>()
        val sold = mutableListOf<String>()

        override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> {
            offered += cardName
            return offers[cardName] ?: AppResult.Success(emptyList())
        }

        override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> {
            sold += cardName
            return AppResult.Success(SalesResult(emptyList()))
        }
    }

    private val shop = FakeShop()
    private val cache = FakeCardPriceCache()
    private val settings = FakeSettingsDataSource()
    private val refresh = RefreshWishlistPricesUseCase(shop, cache, settings)

    @Test
    fun `the offers of every card are asked from the shop and saved without Scryfall`() = runTest {
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(100, "M20 NM"), PriceListing(300, "m20")))
        shop.offers["Shock"] = AppResult.Success(listOf(PriceListing(500, "FOIL M20")))

        val update = refresh(listOf("Opt", "Shock"))

        assertEquals(listOf("Opt", "Shock"), shop.offered)
        assertTrue(shop.sold.isEmpty())
        assertEquals(2, update.updated)
        assertEquals(0, update.failed)
        assertEquals(
            CardPriceRanges(PriceRange(200, 200), null, CardPriceOffer(100)),
            cache.saved[0].second,
        )
        assertEquals(
            CardPriceRanges(null, PriceRange(500, 500), CardPriceOffer(500)),
            cache.saved[1].second,
        )
    }

    @Test
    fun `a card that could not be asked does not stop the others`() = runTest {
        shop.offers["Opt"] = AppResult.Failure(AppError.Network)
        shop.offers["Shock"] = AppResult.Success(listOf(PriceListing(500, "M20")))

        val update = refresh(listOf("Opt", "Shock"))

        assertEquals(listOf("Opt", "Shock"), shop.offered)
        assertEquals(1, update.updated)
        assertEquals(1, update.failed)
        assertEquals(AppError.Network, update.firstError)
        assertEquals(listOf("Shock"), cache.saved.map { it.first })
    }

    @Test
    fun `a rate limit stops the run instead of asking the rest of the cards`() = runTest {
        shop.offers["Opt"] = AppResult.Failure(AppError.RateLimited(60))
        shop.offers["Shock"] = AppResult.Success(listOf(PriceListing(500, "M20")))

        val update = refresh(listOf("Opt", "Shock"))

        assertEquals(listOf("Opt"), shop.offered)
        assertEquals(0, update.updated)
        assertEquals(1, update.failed)
        assertEquals(AppError.RateLimited(60), update.firstError)
    }

    @Test
    fun `the saved prices remember the shop they came from`() = runTest {
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(100, "M20")))

        refresh(listOf("Opt"))

        assertEquals("Shop", cache.savedSource)
    }

    @Test
    fun `no offers remove the earlier prices`() = runTest {
        shop.offers["Opt"] = AppResult.Success(emptyList())

        refresh(listOf("Opt"))

        assertEquals(listOf<Pair<String, CardPriceRanges?>>("Opt" to null), cache.saved)
    }

    @Test
    fun `the cheapest offer of any printing is kept and its new low is returned`() = runTest {
        val old = CardPriceRanges(
            PriceRange(200, 300),
            foil = PriceRange(300, 400),
            bestOffer = CardPriceOffer(200, "Old seller", "https://topdeck.ru/old"),
        )
        cache.seedHistory("Opt", listOf(CardPriceHistoryPoint(TestData.CLOCK.instant(), old, "Shop")))
        shop.offers["Opt"] = AppResult.Success(
            listOf(
                PriceListing(300, "M20 NM", "https://shop.test/expensive", "Shop"),
                PriceListing(150, "2X2 NM", "https://shop.test/cheap", "Cheap seller"),
            ),
        )
        shop.offers["Shock"] = AppResult.Success(listOf(PriceListing(200, "M20")))

        val update = refresh(listOf("Opt", "Shock"))

        // The range is still based on printings, but the tracked price is the cheapest position.
        assertEquals(
            CardPriceRanges(
                PriceRange(150, 300),
                null,
                CardPriceOffer(150, "Cheap seller", "https://shop.test/cheap"),
            ),
            cache.saved.first { it.first == "Opt" }.second,
        )
        assertEquals(
            listOf(WishlistPriceDrop("Opt", 200, 150, "Cheap seller", "https://shop.test/cheap")),
            update.priceDrops,
        )
    }

    @Test
    fun `a drop smaller than the threshold is not reported`() = runTest {
        val old = CardPriceRanges(PriceRange(200, 200), null, CardPriceOffer(200))
        cache.seedHistory("Opt", listOf(CardPriceHistoryPoint(TestData.CLOCK.instant(), old, "Shop")))
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(160, "M20")))

        val update = refresh(listOf("Opt"))

        assertTrue(update.priceDrops.isEmpty())
        assertEquals(1, cache.saved.size)
    }

    @Test
    fun `the threshold is compared with the previous sample, not the all-time low`() = runTest {
        val newest = CardPriceRanges(PriceRange(100, 100), null, CardPriceOffer(100))
        val older = CardPriceRanges(PriceRange(50, 50), null, CardPriceOffer(50))
        cache.seedHistory(
            "Opt",
            listOf(
                CardPriceHistoryPoint(TestData.CLOCK.instant(), newest, "Shop"),
                CardPriceHistoryPoint(TestData.CLOCK.instant(), older, "Shop"),
            ),
        )
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(70, "M20")))

        // 70 is 30% below the previous sample of 100 (even though it is above the older 50).
        val update = refresh(listOf("Opt"))

        assertEquals(listOf(WishlistPriceDrop("Opt", 100, 70)), update.priceDrops)
    }

    @Test
    fun `a lower threshold reports a smaller drop`() = runTest {
        val old = CardPriceRanges(PriceRange(200, 200), null, CardPriceOffer(200))
        cache.seedHistory("Opt", listOf(CardPriceHistoryPoint(TestData.CLOCK.instant(), old, "Shop")))
        settings.wishlistPriceDropThresholdPercent.value = 10
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(180, "M20")))

        val update = refresh(listOf("Opt"))

        assertEquals(listOf(WishlistPriceDrop("Opt", 200, 180)), update.priceDrops)
    }

    @Test
    fun `a higher or equal price and the first saved price are not drops`() = runTest {
        val old = CardPriceRanges(
            PriceRange(100, 200),
            null,
            bestOffer = CardPriceOffer(100),
        )
        cache.seedHistory("Opt", listOf(CardPriceHistoryPoint(TestData.CLOCK.instant(), old, "Shop")))
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(100, "M20")))
        shop.offers["Shock"] = AppResult.Success(listOf(PriceListing(200, "M20")))

        val update = refresh(listOf("Opt", "Shock"))

        assertTrue(update.priceDrops.isEmpty())
    }

    @Test
    fun `history without a cheapest offer does not produce a false drop`() = runTest {
        // A row saved before v27 has no cheapest position; its first new point is only a baseline.
        cache.seedHistory(
            "Opt",
            listOf(CardPriceHistoryPoint(TestData.CLOCK.instant(), CardPriceRanges(PriceRange(200, 300), null), "Shop")),
        )
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(150, "M20")))

        val update = refresh(listOf("Opt"))

        assertTrue(update.priceDrops.isEmpty())
        assertEquals(1, cache.saved.size)
    }
}
