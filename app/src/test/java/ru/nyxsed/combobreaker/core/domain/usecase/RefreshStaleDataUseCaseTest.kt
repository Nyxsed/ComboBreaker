package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.background.WishlistPriceDrop
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceHistoryPoint
import ru.nyxsed.combobreaker.core.domain.price.CardPriceInfo
import ru.nyxsed.combobreaker.core.domain.price.CardPriceOffer
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.price.PriceRange
import ru.nyxsed.combobreaker.core.domain.repository.MoxfieldWishlistRepository
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import ru.nyxsed.combobreaker.core.model.ActiveAuctionLot
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.MoxfieldWishlist
import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.core.model.WishlistChanges
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource
import ru.nyxsed.combobreaker.testutil.FakeCardPriceCache
import ru.nyxsed.combobreaker.testutil.FakeCardRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeSettingsDataSource
import ru.nyxsed.combobreaker.testutil.FakeWishlistAuctionRepository
import ru.nyxsed.combobreaker.testutil.FakeWishlistScanNotifier
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Duration
import java.time.LocalDate

class RefreshStaleDataUseCaseTest {

    private class Shop : CardPriceSource {
        override val shopName = "Shop"
        override fun offersPageUrl(cardName: String) = "https://shop.test/offers"
        override fun salesPageUrl(cardName: String) = "https://shop.test/sales"
        val offers = mutableMapOf<String, AppResult<List<PriceListing>>>()
        val offered = mutableListOf<String>()

        override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> {
            offered += cardName
            return offers[cardName] ?: AppResult.Success(emptyList())
        }

        override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> =
            AppResult.Success(SalesResult(emptyList()))

        var activeAuctions: AppResult<List<ActiveAuctionLot>> = AppResult.Success(emptyList())

        override suspend fun findActiveAuctions(): AppResult<List<ActiveAuctionLot>> = activeAuctions
    }

    private class FakeMoxfield : MoxfieldWishlistRepository {
        var duringFetch: () -> Unit = {}
        var fetches = 0
        var result: AppResult<MoxfieldWishlist> = AppResult.Failure(AppError.Unknown)

        override suspend fun fetch(link: String): AppResult<MoxfieldWishlist> {
            fetches++
            duringFetch()
            return result
        }
    }

    private class FakeWishlist : WishlistRepository {
        override val items = MutableStateFlow<List<WishlistItem>>(emptyList())
        override val source = MutableStateFlow<WishlistSource?>(null)
        override val changes = MutableStateFlow(WishlistChanges())
        val attempts = mutableListOf<java.time.Instant>()

        override suspend fun add(cardName: String) = AppResult.Success(Unit)
        override suspend fun setQuantity(cardName: String, quantity: Int) = AppResult.Success(Unit)
        override suspend fun replaceAll(items: List<WishlistItem>) = AppResult.Success(Unit)

        override suspend fun applySource(
            source: WishlistSource,
            items: List<WishlistItem>,
            expectedSource: WishlistSource?,
        ): AppResult<Unit> {
            if (expectedSource != null && this.source.value != expectedSource) return AppResult.Success(Unit)
            this.source.value = source
            this.items.value = items
            return AppResult.Success(Unit)
        }

        override suspend fun overwriteFromSource(source: WishlistSource, items: List<WishlistItem>) =
            AppResult.Success(Unit)

        override suspend fun unlinkSource() = AppResult.Success(Unit)

        override suspend fun markSourceAttempt(at: java.time.Instant, expectedSource: WishlistSource): AppResult<Boolean> {
            if (source.value != expectedSource) return AppResult.Success(false)
            attempts += at
            source.value = source.value?.copy(lastAttemptAt = at)
            return AppResult.Success(true)
        }
    }

    private val wishlist = FakeWishlist()
    private val moxfield = FakeMoxfield()
    private val shop = Shop()
    private val prices = FakeCardPriceCache()
    private val settings = FakeSettingsDataSource()
    private val refreshPrices = RefreshWishlistPricesUseCase(shop, prices, settings)
    private val decks = FakeDeckRepository()
    private val cards = FakeCardRepository()
    private val cardSource = FakeCardDataSource()
    private val refreshCards = RefreshCardDataUseCase(decks, cards, cardSource)
    private val seenAuctions = FakeWishlistAuctionRepository()
    private val notifier = FakeWishlistScanNotifier()
    private val scanAuctions = ScanWishlistAuctionsUseCase(shop, wishlist, seenAuctions, TestData.CLOCK)
    private val notifyScan = NotifyWishlistScanUseCase(settings, notifier)
    private val useCase = RefreshStaleDataUseCase(
        wishlist, moxfield, refreshPrices, prices, refreshCards, scanAuctions, notifyScan, TestData.CLOCK,
    )

    private fun freshness(name: String) = ru.nyxsed.combobreaker.core.domain.card.CardNames.identityKey(name)

    private val oldSource = WishlistSource(
        "abc", "https://moxfield.com/decks/abc", lastSyncedAt = TestData.NOW.minus(Duration.ofDays(2)),
    )

    @Test
    fun `a late response cannot restore an unlinked list`() = runTest {
        wishlist.source.value = oldSource
        moxfield.duringFetch = { wishlist.source.value = null }
        moxfield.result = AppResult.Success(MoxfieldWishlist(oldSource, listOf(WishlistItem("Opt", 1))))

        assertTrue(useCase() is AppResult.Success)
        assertEquals(null, wishlist.source.value)
        assertTrue(wishlist.items.value.isEmpty())
    }

    @Test
    fun `an unavailable list does not block local prices or library data`() = runTest {
        wishlist.source.value = oldSource
        wishlist.items.value = listOf(WishlistItem("Opt", 1))
        moxfield.result = AppResult.Failure(AppError.DeckNotAvailable)
        cards.inDecks = listOf(Card(1, "Shock"))
        cardSource.add("Shock")

        assertTrue(useCase() is AppResult.Success)
        assertEquals(listOf("Opt"), shop.offered)
        assertEquals(setOf(1L), cards.savedData.keys)
        assertEquals(TestData.NOW, wishlist.source.value?.lastAttemptAt)
    }

    @Test
    fun `a private list does not block prices but a lost connection still retries`() = runTest {
        wishlist.source.value = oldSource
        wishlist.items.value = listOf(WishlistItem("Opt", 1))
        moxfield.result = AppResult.Failure(AppError.Remote(403))
        assertTrue(useCase() is AppResult.Success)
        assertEquals(listOf("Opt"), shop.offered)

        wishlist.source.value = oldSource
        moxfield.result = AppResult.Failure(AppError.Network)
        assertEquals(AppResult.Failure(AppError.Network), useCase())
        assertEquals(listOf("Opt"), shop.offered)
    }

    @Test
    fun `a rate limit after an invalid response still schedules a retry`() = runTest {
        wishlist.items.value = listOf(WishlistItem("Opt", 1), WishlistItem("Shock", 1), WishlistItem("Bolt", 1))
        shop.offers["Opt"] = AppResult.Failure(AppError.InvalidData)
        shop.offers["Shock"] = AppResult.Failure(AppError.RateLimited(60))

        assertEquals(AppResult.Failure(AppError.RateLimited(60)), useCase())
        assertEquals(listOf("Opt", "Shock"), shop.offered)
    }

    @Test
    fun `only stale prices and old or missing card data are refreshed`() = runTest {
        val now = TestData.NOW
        wishlist.items.value = listOf(
            WishlistItem("Fresh price", 1),
            WishlistItem("Old price", 1),
            WishlistItem("New card", 1),
        )
        prices.priceInfo = mapOf(
            freshness("Fresh price") to CardPriceInfo(now.minus(Duration.ofHours(1)), "Shop"),
            freshness("Old price") to CardPriceInfo(now.minus(Duration.ofHours(25)), "Shop"),
        )
        shop.offers["Old price"] = AppResult.Success(listOf(PriceListing(100, "M20")))
        shop.offers["New card"] = AppResult.Success(listOf(PriceListing(200, "M20")))
        cards.inDecks = listOf(
            Card(1, "Fresh card", scryfallSyncedAt = now.minus(Duration.ofHours(1))),
            Card(2, "Old card", scryfallSyncedAt = now.minus(Duration.ofHours(25))),
            Card(3, "Missing card"),
        )
        cardSource.add("Fresh card")
        cardSource.add("Old card")
        cardSource.add("Missing card")

        val outcome = (useCase() as AppResult.Success).data

        assertEquals(listOf("Old price", "New card"), shop.offered)
        assertEquals(listOf(listOf("Old card", "Missing card")), cardSource.lookups)
        assertEquals(setOf(2L, 3L), cards.savedData.keys)
        assertEquals(2, outcome.pricesUpdated)
        assertEquals(2, outcome.cardsUpdated)
        assertTrue(moxfield.fetches == 0)
    }

    @Test
    fun `a rate limit stops the run and is returned for a retry`() = runTest {
        wishlist.items.value = listOf(WishlistItem("Opt", 1), WishlistItem("Shock", 1))
        shop.offers["Opt"] = AppResult.Failure(AppError.RateLimited(120))

        val result = useCase()

        assertEquals(AppResult.Failure(AppError.RateLimited(120)), result)
        assertEquals(listOf("Opt"), shop.offered)
        assertTrue(cardSource.lookups.isEmpty())
    }

    @Test
    fun `a linked wish list is read once a day and its prices follow`() = runTest {
        val linked = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = TestData.NOW.minus(Duration.ofDays(2)),
        )
        wishlist.source.value = linked
        wishlist.items.value = listOf(WishlistItem("Opt", 1, manual = false))
        moxfield.result = AppResult.Success(
            MoxfieldWishlist(
                source = linked.copy(lastAttemptAt = TestData.NOW, lastSyncedAt = TestData.NOW),
                items = listOf(WishlistItem("Opt", 1, manual = false), WishlistItem("Shock", 1, manual = false)),
            ),
        )
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(100, "M20")))
        shop.offers["Shock"] = AppResult.Success(listOf(PriceListing(200, "M20")))

        useCase()

        assertEquals(1, moxfield.fetches)
        assertEquals(listOf(TestData.NOW), wishlist.attempts)
        assertEquals(listOf("Opt", "Shock"), wishlist.items.value.map { it.name })
        assertEquals(listOf("Opt", "Shock"), shop.offered)
    }

    @Test
    fun `price drops and new auctions of one run arrive in one summary`() = runTest {
        wishlist.items.value = listOf(WishlistItem("Opt", 1))
        prices.seedHistory(
            "Opt",
            listOf(
                CardPriceHistoryPoint(
                    TestData.NOW,
                    CardPriceRanges(PriceRange(100, 200), null, CardPriceOffer(200)),
                    "Shop",
                ),
            ),
        )
        shop.offers["Opt"] = AppResult.Success(listOf(PriceListing(150, "M20 NM")))
        shop.activeAuctions = AppResult.Success(
            listOf(
                ActiveAuctionLot(
                    id = "10",
                    title = "Opt (M20 #1) NM",
                    url = "https://topdeck.ru/apps/toptrade/auctions/10",
                    price = 500,
                ),
            ),
        )

        assertTrue(useCase() is AppResult.Success)

        assertEquals(1, notifier.notices.size)
        val notice = notifier.notices.single()
        assertEquals(listOf(WishlistPriceDrop("Opt", 200, 150)), notice.priceDrops)
        assertEquals(listOf("Opt"), notice.auctions.map { it.cardName })
        assertEquals("10", notice.auctions.single().lot.id)
    }

    @Test
    fun `a recent attempt of the linked wish list is not repeated`() = runTest {
        val linked = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = TestData.NOW.minus(Duration.ofDays(2)),
            lastAttemptAt = TestData.NOW.minus(Duration.ofHours(2)),
        )
        wishlist.source.value = linked
        wishlist.items.value = emptyList()

        useCase()

        assertEquals(0, moxfield.fetches)
        assertTrue(cards.savedData.isEmpty())
    }
}
