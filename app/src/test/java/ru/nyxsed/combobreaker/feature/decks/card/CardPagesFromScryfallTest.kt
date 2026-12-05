package ru.nyxsed.combobreaker.feature.decks.card

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardPricesUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshCardDataUseCase
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.cardsearch.CardSearchState
import ru.nyxsed.combobreaker.feature.cardsearch.CardSearchViewModel
import ru.nyxsed.combobreaker.feature.decks.navigation.ScryfallCardRoute
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource
import ru.nyxsed.combobreaker.testutil.FakeCardPriceCache
import ru.nyxsed.combobreaker.testutil.FakeCardRepository
import ru.nyxsed.combobreaker.testutil.FakeComboRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.NoSets
import ru.nyxsed.combobreaker.testutil.NoShop
import ru.nyxsed.combobreaker.testutil.TestData

/** Cards read from Scryfall: a card of a deck that loads what it lacks, a card outside any deck, the search. */
@RunWith(RobolectricTestRunner::class)
class CardPagesFromScryfallTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val cards = FakeCardRepository()
    private val source = FakeCardDataSource()
    private val noPrices = FindCardPricesUseCase(NoShop, NoSets, TestData.CLOCK)
    private val cache = FakeCardPriceCache()

    private fun TestScope.keepActive(flow: Flow<*>) {
        flow.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
    }

    private fun deckCardPage(card: Card, board: DeckBoard = DeckBoard.MAIN): CardDetailsViewModel {
        decks.cards.value = mapOf(1L to listOf(DeckCard(card, 2, board)))
        return CardDetailsViewModel(
            SavedStateHandle(mapOf("deckId" to 1L, "cardId" to card.id)),
            decks,
            FakeComboRepository(),
            cards,
            FakeMatchupRepository(),
            RefreshCardDataUseCase(decks, cards, source),
            noPrices,
            cache,
        )
    }

    @Test
    fun `a card of a deck that Scryfall never described is loaded when its page opens`() = runTest {
        val opt = source.add("Opt")
        source.rulingsOf[opt.id] = listOf(CardRuling("wotc", "2020-01-01", "Scry."))

        deckCardPage(Card(5, "Opt"))

        assertEquals(listOf(listOf("Opt")), source.lookups)
        assertEquals(setOf(5L), cards.savedData.keys)
    }

    @Test
    fun `a card that was updated is not asked about again, nor is a token`() = runTest {
        deckCardPage(Card(5, "Opt", scryfallSyncedAt = TestData.NOW, rulingsSyncedAt = TestData.NOW))
        deckCardPage(Card(6, "Goblin"), DeckBoard.TOKENS)

        assertTrue(source.lookups.isEmpty())
    }

    @Test
    fun `a page without a connection still opens`() = runTest {
        source.failure = AppError.Network

        val viewModel = deckCardPage(Card(5, "Opt"))
        keepActive(viewModel.uiState)

        assertTrue(viewModel.uiState.value is UiState.Success)
    }

    @Test
    fun `a card outside any deck is read with its rulings and marked as a preview`() = runTest {
        val shock = source.add("Shock")
        source.rulingsOf[shock.id] = listOf(CardRuling("wotc", "2020-01-01", "Two damage."))
        val viewModel = ScryfallCardDetailsViewModel(
            SavedStateHandle(route = ScryfallCardRoute(shock.id)),
            source,
            noPrices,
            cache,
        )
        keepActive(viewModel.uiState)

        val details = (viewModel.uiState.value as UiState.Success).data

        assertEquals("Shock", details.card.name)
        assertTrue(details.isPreview)
        assertTrue(details.entries.isEmpty())
        assertEquals(listOf("Two damage."), details.rulings.map { it.comment })
        assertEquals(shock.printing, details.printing)
    }

    @Test
    fun `a card opened by its name, as from the wish list, is read with its rulings`() = runTest {
        val opt = source.add("Opt")
        source.rulingsOf[opt.id] = listOf(CardRuling("wotc", "2020-01-01", "Scry."))
        val viewModel = ScryfallCardDetailsViewModel(
            SavedStateHandle(route = ScryfallCardRoute(cardName = "Opt")),
            source,
            noPrices,
            cache,
        )
        keepActive(viewModel.uiState)

        val details = (viewModel.uiState.value as UiState.Success).data

        assertEquals("Opt", details.card.name)
        assertTrue(details.isPreview)
        assertEquals(listOf("Scry."), details.rulings.map { it.comment })
        assertEquals(listOf(listOf("Opt")), source.lookups)
    }

    @Test
    fun `the price of a card outside any deck is searched on request`() = runTest {
        val shock = source.add("Shock")
        val viewModel = ScryfallCardDetailsViewModel(
            SavedStateHandle(route = ScryfallCardRoute(shock.id)),
            source,
            noPrices,
            cache,
        )
        keepActive(viewModel.uiState)
        assertEquals(CardPricesState.Idle, viewModel.prices.value)

        viewModel.onFindPrices()

        val loaded = viewModel.prices.value as CardPricesState.Loaded
        assertEquals(NoShop.shopName, loaded.prices.shopName)
    }

    @Test
    fun `an unknown card is an error`() = runTest {
        val viewModel = ScryfallCardDetailsViewModel(
            SavedStateHandle(route = ScryfallCardRoute("nope")),
            source,
            noPrices,
            cache,
        )
        keepActive(viewModel.uiState)

        assertEquals(UiState.Error(AppError.NotFound), viewModel.uiState.value)
    }

    @Test
    fun `the search waits for the user to stop typing, pages on and tells nothing found`() = runTest {
        source.searchPages = listOf(listOf(source.add("Shock")), listOf(source.add("Bolt")))
        val viewModel = CardSearchViewModel(source)

        viewModel.onQueryChange("burn")
        assertEquals(CardSearchState.Loading, viewModel.uiState.value.search)
        assertTrue(source.searches.isEmpty())
        advanceTimeBy(600)
        assertEquals(listOf("burn" to 1), source.searches)
        val first = viewModel.uiState.value.search as CardSearchState.Results
        assertEquals(listOf("Shock"), first.cards.map { it.name })
        assertTrue(first.hasMore)

        viewModel.onLoadMore()
        val all = viewModel.uiState.value.search as CardSearchState.Results
        assertEquals(listOf("Shock", "Bolt"), all.cards.map { it.name })

        source.searchPages = emptyList()
        viewModel.onSearchNow()
        advanceTimeBy(1)
        assertEquals(CardSearchState.NothingFound, viewModel.uiState.value.search)

        source.failure = AppError.InvalidQuery
        viewModel.onSearchNow()
        advanceTimeBy(1)
        assertEquals(CardSearchState.Failed(AppError.InvalidQuery), viewModel.uiState.value.search)

        viewModel.onQueryChange("")
        assertEquals(CardSearchState.Idle, viewModel.uiState.value.search)
    }
}
