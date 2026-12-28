package ru.nyxsed.combobreaker.feature.wishlist

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MoxfieldWishlistRepository
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import ru.nyxsed.combobreaker.core.domain.usecase.NotifyWishlistScanUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshWishlistPricesUseCase
import ru.nyxsed.combobreaker.core.model.MoxfieldWishlist
import ru.nyxsed.combobreaker.core.model.WishlistChanges
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import ru.nyxsed.combobreaker.testutil.FakeCardPriceCache
import ru.nyxsed.combobreaker.testutil.FakeSettingsDataSource
import ru.nyxsed.combobreaker.testutil.FakeWishlistScanNotifier
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.NoShop
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class WishlistViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeWishlistRepository()
    private val moxfield = FakeMoxfieldWishlistRepository()
    private val priceCache = FakeCardPriceCache()
    private val settings = FakeSettingsDataSource()
    private val prices = RefreshWishlistPricesUseCase(NoShop, priceCache, settings)
    private val notifier = FakeWishlistScanNotifier()
    private val notifyScan = NotifyWishlistScanUseCase(settings, notifier)
    private val clock = Clock.fixed(Instant.ofEpochMilli(100_000), ZoneOffset.UTC)

    private fun createViewModel() =
        WishlistViewModel(repository, moxfield, priceCache, prices, notifyScan, clock)

    @Test
    fun `price history of a card is opened and closed`() = runTest {
        val point = ru.nyxsed.combobreaker.core.domain.price.CardPriceHistoryPoint(
            TestData.NOW,
            ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges(
                ru.nyxsed.combobreaker.core.domain.price.PriceRange(100, 200),
                null,
            ),
            "TOPdeck",
        )
        priceCache.seedHistory("Opt", listOf(point))
        val viewModel = createViewModel()

        viewModel.onShowPriceHistory("Opt")
        advanceUntilIdle()
        assertEquals("Opt", viewModel.history.value?.cardName)
        assertEquals(listOf(point), viewModel.history.value?.points)

        viewModel.onDismissPriceHistory()
        assertNull(viewModel.history.value)
    }

    @Test
    fun `opening a linked list reads it again`() = runTest {
        val source = source()
        repository.source.value = source
        moxfield.result = AppResult.Success(
            MoxfieldWishlist(source.copy(lastSyncedAt = Instant.ofEpochMilli(20)), listOf(item("Opt", 2))),
        )

        createViewModel().onOpened()
        advanceUntilIdle()

        assertEquals(source.url, moxfield.link)
        assertEquals(listOf(item("Opt", 2)), repository.items.value)
    }

    @Test
    fun `opening again within a day does not read the linked list`() = runTest {
        repository.source.value = source().copy(lastAttemptAt = Instant.ofEpochMilli(90_000))

        createViewModel().onOpened()
        advanceUntilIdle()

        assertEquals(0, moxfield.fetchCount)
    }

    @Test
    fun `a failed attempt also waits before the next automatic read`() = runTest {
        repository.source.value = source()
        moxfield.result = AppResult.Failure(AppError.Network)

        val viewModel = createViewModel()
        viewModel.onOpened()
        advanceUntilIdle()

        assertEquals(AppError.Network, viewModel.error.value)
        assertEquals(1, moxfield.fetchCount)

        viewModel.onErrorShown()
        viewModel.onOpened()
        advanceUntilIdle()

        assertEquals(1, moxfield.fetchCount)
    }

    @Test
    fun `linking a list keeps it as the source`() = runTest {
        val source = source()
        moxfield.result = AppResult.Success(MoxfieldWishlist(source, listOf(item("Opt", 2))))

        val viewModel = createViewModel()
        viewModel.onLink("https://moxfield.com/decks/abc")
        advanceUntilIdle()

        assertEquals("https://moxfield.com/decks/abc", moxfield.link)
        assertEquals(source, repository.source.value)
        assertNull(viewModel.linkError.value)
    }

    @Test
    fun `a bad link is reported without changing the source`() = runTest {
        moxfield.result = AppResult.Failure(AppError.NotAWishlist)

        val viewModel = createViewModel()
        viewModel.onLink("https://moxfield.com/decks/abc")
        advanceUntilIdle()

        assertEquals(AppError.NotAWishlist, viewModel.linkError.value)
        assertNull(repository.source.value)
    }

    @Test
    fun `manual refresh reads the linked list even after a recent attempt`() = runTest {
        val source = source().copy(lastAttemptAt = Instant.ofEpochMilli(90_000))
        repository.source.value = source
        moxfield.result = AppResult.Success(
            MoxfieldWishlist(source.copy(lastSyncedAt = Instant.ofEpochMilli(100_000)), listOf(item("Opt", 2))),
        )

        val viewModel = createViewModel()
        viewModel.onRefresh()
        advanceUntilIdle()

        assertEquals(1, moxfield.fetchCount)
        assertEquals(listOf(item("Opt", 2)), repository.items.value)
    }

    @Test
    fun `forced refresh replaces the list with the Moxfield cards`() = runTest {
        val source = source()
        repository.source.value = source
        repository.items.value = listOf(WishlistItem("Sol Ring", 1), WishlistItem("Opt", 4, manual = false))
        val remote = listOf(item("Opt", 2))
        moxfield.result = AppResult.Success(
            MoxfieldWishlist(source.copy(lastSyncedAt = Instant.ofEpochMilli(100_000)), remote),
        )

        val viewModel = createViewModel()
        viewModel.onOverwriteFromMoxfield()
        advanceUntilIdle()

        assertEquals(1, moxfield.fetchCount)
        assertEquals(1, repository.overwrites)
        assertEquals(remote, repository.items.value)
    }

    private fun source() = WishlistSource(
        publicId = "abc",
        url = "https://moxfield.com/decks/abc",
        name = "Wish list",
        lastSyncedAt = Instant.ofEpochMilli(10),
    )

    private fun item(name: String, quantity: Int) = WishlistItem(name, quantity, manual = false)

    private class FakeMoxfieldWishlistRepository : MoxfieldWishlistRepository {
        var link: String? = null
        var fetchCount = 0
        var result: AppResult<MoxfieldWishlist> = AppResult.Failure(AppError.Unknown)

        override suspend fun fetch(link: String): AppResult<MoxfieldWishlist> {
            this.link = link
            fetchCount++
            return result
        }
    }

    private class FakeWishlistRepository : WishlistRepository {
        override val items = MutableStateFlow<List<WishlistItem>>(emptyList())
        override val source = MutableStateFlow<WishlistSource?>(null)
        override val changes = MutableStateFlow(WishlistChanges())
        var overwrites = 0

        override suspend fun add(cardName: String): AppResult<Unit> {
            val existing = items.value.firstOrNull { it.name.equals(cardName, ignoreCase = true) }
            items.value = if (existing == null) {
                items.value + WishlistItem(cardName, 1)
            } else {
                items.value.map {
                    if (it.name.equals(cardName, ignoreCase = true)) it.copy(quantity = it.quantity + 1, manual = true) else it
                }
            }
            return AppResult.Success(Unit)
        }

        override suspend fun setQuantity(cardName: String, quantity: Int): AppResult<Unit> {
            items.value = if (quantity <= 0) {
                items.value.filterNot { it.name.equals(cardName, ignoreCase = true) }
            } else {
                items.value.map { if (it.name.equals(cardName, ignoreCase = true)) it.copy(quantity = quantity) else it }
            }
            return AppResult.Success(Unit)
        }

        override suspend fun replaceAll(items: List<WishlistItem>): AppResult<Unit> {
            this.items.value = items
            return AppResult.Success(Unit)
        }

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

        override suspend fun overwriteFromSource(source: WishlistSource, items: List<WishlistItem>): AppResult<Unit> {
            overwrites++
            this.source.value = source
            this.items.value = items
            return AppResult.Success(Unit)
        }

        override suspend fun unlinkSource(): AppResult<Unit> {
            source.value = null
            return AppResult.Success(Unit)
        }

        override suspend fun markSourceAttempt(at: Instant, expectedSource: WishlistSource): AppResult<Boolean> {
            if (source.value != expectedSource) return AppResult.Success(false)
            source.value = source.value?.copy(lastAttemptAt = at)
            return AppResult.Success(true)
        }
    }
}
