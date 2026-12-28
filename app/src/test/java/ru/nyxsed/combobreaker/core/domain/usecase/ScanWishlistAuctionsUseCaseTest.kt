package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.background.WishlistAuctionMatch
import ru.nyxsed.combobreaker.core.domain.background.WishlistPriceDrop
import ru.nyxsed.combobreaker.core.domain.background.WishlistScanNotice
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import ru.nyxsed.combobreaker.core.model.ActiveAuctionLot
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MoxfieldWishlist
import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.model.WishlistChanges
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import ru.nyxsed.combobreaker.testutil.FakeSettingsDataSource
import ru.nyxsed.combobreaker.testutil.FakeWishlistAuctionRepository
import ru.nyxsed.combobreaker.testutil.FakeWishlistScanNotifier
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Instant
import java.time.LocalDate

class ScanWishlistAuctionsUseCaseTest {

    private class FakeShop : CardPriceSource {
        override val shopName = "Shop"
        override fun offersPageUrl(cardName: String) = "https://shop.test/offers"
        override fun salesPageUrl(cardName: String) = "https://shop.test/sales"
        var lots: AppResult<List<ActiveAuctionLot>> = AppResult.Success(emptyList())
        override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> = AppResult.Success(emptyList())
        override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> =
            AppResult.Success(SalesResult(emptyList()))
        override suspend fun findActiveAuctions(): AppResult<List<ActiveAuctionLot>> = lots
    }

    private class FakeWishlist : WishlistRepository {
        override val items = MutableStateFlow<List<WishlistItem>>(emptyList())
        override val source = MutableStateFlow<WishlistSource?>(null)
        override val changes = MutableStateFlow(WishlistChanges())
        override suspend fun add(cardName: String) = AppResult.Success(Unit)
        override suspend fun setQuantity(cardName: String, quantity: Int) = AppResult.Success(Unit)
        override suspend fun replaceAll(items: List<WishlistItem>) = AppResult.Success(Unit)
        override suspend fun applySource(
            source: WishlistSource,
            items: List<WishlistItem>,
            expectedSource: WishlistSource?,
        ) = AppResult.Success(Unit)
        override suspend fun overwriteFromSource(source: WishlistSource, items: List<WishlistItem>) = AppResult.Success(Unit)
        override suspend fun unlinkSource() = AppResult.Success(Unit)
        override suspend fun markSourceAttempt(at: Instant, expectedSource: WishlistSource) = AppResult.Success(true)
    }

    private val shop = FakeShop()
    private val wishlist = FakeWishlist()
    private val seen = FakeWishlistAuctionRepository()
    private val useCase = ScanWishlistAuctionsUseCase(shop, wishlist, seen, TestData.CLOCK)

    private fun lot(id: String, title: String, price: Int = 500) = ActiveAuctionLot(
        id = id,
        title = title,
        url = "https://topdeck.ru/apps/toptrade/auctions/$id",
        price = price,
        sellerName = "Seller",
    )

    @Test
    fun `a new matching lot is reported once and remembered`() = runTest {
        wishlist.items.value = listOf(WishlistItem("Opt", 1), WishlistItem("Sol Ring", 1))
        shop.lots = AppResult.Success(
            listOf(
                lot("10", "Opt (M20 #1) NM"),
                lot("11", "Optical Optic (M20)"),
                lot("12", "Sol Ring ENG NM"),
            ),
        )

        val first = (useCase() as AppResult.Success).data
        assertEquals(listOf("Opt", "Sol Ring"), first.map { it.cardName })
        assertEquals(setOf("10", "12"), seen.stored.map { it.auctionId }.toSet())

        val second = (useCase() as AppResult.Success).data
        assertTrue(second.isEmpty())
        // The remembered time stays the same and the old lots stay remembered.
        assertEquals(TestData.CLOCK.millis(), seen.stored.first().seenAt)
    }

    @Test
    fun `a lot that disappeared is forgotten and a new one is reported`() = runTest {
        wishlist.items.value = listOf(WishlistItem("Opt", 1))
        shop.lots = AppResult.Success(listOf(lot("10", "Opt (M20 #1)")))
        useCase()

        shop.lots = AppResult.Success(listOf(lot("11", "Opt (2X2 #1)")))
        val next = (useCase() as AppResult.Success).data

        assertEquals(listOf("11"), next.map { it.lot.id })
        assertEquals(listOf("11"), seen.stored.map { it.auctionId })
    }

    @Test
    fun `a failed scan does not forget what was already seen`() = runTest {
        wishlist.items.value = listOf(WishlistItem("Opt", 1))
        shop.lots = AppResult.Success(listOf(lot("10", "Opt (M20 #1)")))
        useCase()

        shop.lots = AppResult.Failure(AppError.Network)

        assertEquals(AppResult.Failure(AppError.Network), useCase())
        assertEquals(listOf("10"), seen.stored.map { it.auctionId })
    }

    @Test
    fun `an empty wish list clears the remembered lots without asking the shop`() = runTest {
        seen.stored += ru.nyxsed.combobreaker.core.domain.repository.SeenAuctionMatch("10", "opt", 1)
        shop.lots = AppResult.Failure(AppError.Network)

        assertEquals(AppResult.Success(emptyList<WishlistAuctionMatch>()), useCase())
        assertTrue(seen.stored.isEmpty())
    }

    @Test
    fun `one notification carries price drops and new auctions together`() = runTest {
        val notifier = FakeWishlistScanNotifier()
        val settings = FakeSettingsDataSource()
        val notify = NotifyWishlistScanUseCase(settings, notifier)
        val drops = listOf(WishlistPriceDrop("Opt", 200, 150, "Seller", "https://shop.test/opt"))
        val auctions = listOf(WishlistAuctionMatch("Sol Ring", lot("12", "Sol Ring ENG NM")))

        notify(drops, auctions)
        assertEquals(listOf(WishlistScanNotice(drops, auctions)), notifier.notices)

        settings.wishlistPriceNotificationsEnabled.value = false
        notify(drops, auctions)
        assertEquals(1, notifier.notices.size)

        settings.wishlistPriceNotificationsEnabled.value = true
        notify()
        assertEquals(1, notifier.notices.size)
    }
}
