package ru.nyxsed.combobreaker.feature.decks.card

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceOffer
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.price.PriceRange
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardPricesUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshCardDataUseCase
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource
import ru.nyxsed.combobreaker.testutil.FakeCardPriceCache
import ru.nyxsed.combobreaker.testutil.FakeCardRepository
import ru.nyxsed.combobreaker.testutil.FakeComboRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.NoSets
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.LocalDate

/** The search for the price of the card of the details page: it starts only on request. */
@OptIn(ExperimentalCoroutinesApi::class)
class CardDetailsPricesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class ControlledShop : CardPriceSource {
        override val shopName = "Shop"
        override fun offersPageUrl(cardName: String) = "https://shop.test/offers"
        override fun salesPageUrl(cardName: String) = "https://shop.test/sales"
        var offers = CompletableDeferred<AppResult<List<PriceListing>>>()
        val names = mutableListOf<String>()
        override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> {
            names += cardName
            return offers.await()
        }

        override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> =
            AppResult.Success(SalesResult(emptyList()))
    }

    private val shop = ControlledShop()
    private val decks = FakeDeckRepository()
    private val cache = FakeCardPriceCache()

    @Before
    fun setUp() {
        decks.cards.value = mapOf(1L to listOf(TestData.deckCard(10, "Field of the Dead", 1, DeckBoard.MAIN)))
    }

    private fun TestScope.viewModel(): CardDetailsViewModel {
        val viewModel = CardDetailsViewModel(
            SavedStateHandle(mapOf("deckId" to 1L, "cardId" to 10L)),
            decks,
            FakeComboRepository(),
            FakeCardRepository(),
            FakeMatchupRepository(),
            RefreshCardDataUseCase(decks, FakeCardRepository(), FakeCardDataSource()),
            FindCardPricesUseCase(shop, NoSets, TestData.CLOCK),
            cache,
        )
        viewModel.uiState.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        return viewModel
    }

    @Test
    fun `nothing is searched until the user asks`() = runTest {
        val viewModel = viewModel()

        assertEquals(CardPricesState.Idle, viewModel.prices.value)
        assertTrue(shop.names.isEmpty())
    }

    @Test
    fun `the prices saved earlier are shown before a new search`() = runTest {
        val saved = CardPriceRanges(PriceRange(900, 1200), foil = PriceRange(3000, 3000))
        cache.saveRanges("Field of the Dead", saved)

        val viewModel = viewModel()

        assertEquals(saved, viewModel.cachedRanges.value)
        assertEquals(CardPricesState.Idle, viewModel.prices.value)
    }

    @Test
    fun `the answer of the search is saved and replaces the earlier prices`() = runTest {
        cache.saveRanges("Field of the Dead", CardPriceRanges(PriceRange(1, 2), null))
        val viewModel = viewModel()

        viewModel.onFindPrices()
        shop.offers.complete(AppResult.Success(listOf(PriceListing(1200, "M20"), PriceListing(1400, "m20"))))

        assertEquals(
            CardPriceRanges(PriceRange(1300, 1300), null, CardPriceOffer(1200)),
            cache.saved.last().second,
        )
        assertEquals(cache.saved.last().second, viewModel.cachedRanges.value)
    }

    @Test
    fun `the prices are saved again when the sets regroup them`() = runTest {
        val offer = PriceListing(1200, "M20 NM")
        shop.offers = CompletableDeferred(AppResult.Success(listOf(offer)))
        val sets = CompletableDeferred<AppResult<List<CardSet>>>()
        val viewModel = CardDetailsViewModel(
            SavedStateHandle(mapOf("deckId" to 1L, "cardId" to 10L)),
            decks,
            FakeComboRepository(),
            FakeCardRepository(),
            FakeMatchupRepository(),
            RefreshCardDataUseCase(decks, FakeCardRepository(), FakeCardDataSource()),
            FindCardPricesUseCase(
                shop,
                object : CardSetSource {
                    override suspend fun setsOf(cardName: String) = sets.await()
                },
                TestData.CLOCK,
            ),
            cache,
        )
        viewModel.uiState.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))

        viewModel.onFindPrices()
        assertEquals(1, cache.saved.size)

        sets.complete(AppResult.Success(listOf(CardSet("m20", "Core Set 2020"))))

        assertEquals(2, cache.saved.size)
    }

    @Test
    fun `searches for the card of the page and shows the prices`() = runTest {
        val viewModel = viewModel()

        viewModel.onFindPrices()
        assertEquals(CardPricesState.Loading, viewModel.prices.value)
        shop.offers.complete(AppResult.Success(listOf(PriceListing(1200, "M20"), PriceListing(1400, "m20"))))

        assertEquals(listOf("Field of the Dead"), shop.names)
        val loaded = viewModel.prices.value as CardPricesState.Loaded
        assertEquals("Shop", loaded.prices.shopName)
        assertEquals(1300, (loaded.prices.offers as AppResult.Success).data.groups.single().average)
    }

    @Test
    fun `a search that is running is not started twice`() = runTest {
        val viewModel = viewModel()

        viewModel.onFindPrices()
        viewModel.onFindPrices()
        shop.offers.complete(AppResult.Success(emptyList()))

        assertEquals(1, shop.names.size)
    }

    @Test
    fun `the search can be repeated after it ended`() = runTest {
        val viewModel = viewModel()
        viewModel.onFindPrices()
        shop.offers.complete(AppResult.Success(emptyList()))
        shop.offers = CompletableDeferred()

        viewModel.onFindPrices()

        assertEquals(CardPricesState.Loading, viewModel.prices.value)
        assertEquals(2, shop.names.size)
    }

    @Test
    fun `prices are shown when the sets of the card cannot be loaded`() = runTest {
        val viewModel = CardDetailsViewModel(
            SavedStateHandle(mapOf("deckId" to 1L, "cardId" to 10L)),
            decks,
            FakeComboRepository(),
            FakeCardRepository(),
            FakeMatchupRepository(),
            RefreshCardDataUseCase(decks, FakeCardRepository(), FakeCardDataSource()),
            FindCardPricesUseCase(
                shop,
                object : CardSetSource {
                    override suspend fun setsOf(cardName: String): AppResult<List<CardSet>> = AppResult.Failure(AppError.Network)
                },
                TestData.CLOCK,
            ),
            cache,
        )
        viewModel.uiState.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))

        viewModel.onFindPrices()
        shop.offers.complete(AppResult.Success(emptyList()))

        assertTrue((viewModel.prices.value as CardPricesState.Loaded).prices.setsGuessed)
    }
}
