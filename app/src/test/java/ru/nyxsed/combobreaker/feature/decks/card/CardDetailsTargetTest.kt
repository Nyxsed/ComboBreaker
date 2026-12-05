package ru.nyxsed.combobreaker.feature.decks.card

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshCardDataUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardPricesUseCase
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.SavedComboSearch
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.combos.details.ComboDetails
import ru.nyxsed.combobreaker.feature.combos.details.ComboDetailsViewModel
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource
import ru.nyxsed.combobreaker.testutil.FakeCardPriceCache
import ru.nyxsed.combobreaker.testutil.FakeCardRepository
import ru.nyxsed.combobreaker.testutil.FakeComboProvider
import ru.nyxsed.combobreaker.testutil.FakeComboRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.NoSets
import ru.nyxsed.combobreaker.testutil.NoShop
import ru.nyxsed.combobreaker.testutil.TestData

/** What combo details pass on to card details, and what card details show for it. */
@OptIn(ExperimentalCoroutinesApi::class)
class CardDetailsTargetTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val combos = FakeComboRepository()
    private val matchups = FakeMatchupRepository()
    private val noPrices = FindCardPricesUseCase(NoShop, NoSets, TestData.CLOCK)

    @Before
    fun setUp() {
        decks.cards.value = mapOf(
            1L to listOf(
                TestData.deckCard(10, "In deck", 2, DeckBoard.MAIN),
                TestData.deckCard(10, "In deck", 1, DeckBoard.SIDEBOARD),
            ),
        )
        val combo = Combo(
            id = "c",
            cards = listOf(
                ComboCard("In deck", oracleId = "o-in"),
                ComboCard("Missing", oracleId = "o-missing", typeLine = "Instant", imageUrl = "https://img/missing"),
            ),
            url = "",
        )
        combos.searches.value = mapOf(
            1L to SavedComboSearch(
                "Fake", "", TestData.NOW, listOf(ComboMatch(ComboCategory.ALMOST_INCLUDED, combo)),
                isComplete = true, totalAvailable = 1,
            ),
        )
    }

    private fun TestScope.keepActive(flow: kotlinx.coroutines.flow.Flow<*>) {
        flow.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
    }

    private fun TestScope.cardDetails(vararg arguments: Pair<String, Any?>): UiState<CardDetails> {
        val viewModel = CardDetailsViewModel(
            SavedStateHandle(mapOf("deckId" to 1L, *arguments)),
            decks,
            combos,
            FakeCardRepository(),
            matchups,
            RefreshCardDataUseCase(decks, FakeCardRepository(), FakeCardDataSource()),
            noPrices,
            FakeCardPriceCache(),
        )
        keepActive(viewModel.uiState)
        return viewModel.uiState.value
    }

    private fun UiState<CardDetails>.data() = (this as UiState.Success).data

    @Test
    fun `combo details link a combo card to the deck's own card`() = runTest {
        val viewModel = ComboDetailsViewModel(
            SavedStateHandle(mapOf("deckId" to 1L, "comboId" to "c")),
            combos,
            decks,
            FakeComboProvider(),
        )
        keepActive(viewModel.uiState)

        val details: ComboDetails = (viewModel.uiState.value as UiState.Success).data

        assertEquals(listOf(10L, null), details.cards.map { it.deckCard?.card?.id })
        assertEquals(1L, details.deckId)
    }

    @Test
    fun `a card of the deck is opened by its id with all its entries`() = runTest {
        val details = cardDetails("cardId" to 10L).data()

        assertEquals("In deck", details.card.name)
        assertEquals(listOf(DeckBoard.MAIN, DeckBoard.SIDEBOARD), details.entries.map { it.board })
    }

    @Test
    fun `a sideboard card shows the matchups that bring it in`() = runTest {
        matchups.plans.value = listOf(
            TestData.plan(id = 1, opponent = "Burn", changes = listOf(TestData.change(10, "In deck", SideboardAction.IN, 2))),
            TestData.plan(id = 2, opponent = "Elves"),
        )

        val usage = cardDetails("cardId" to 10L).data().sideboardUsage

        assertEquals(listOf("Burn"), usage?.matchups?.map { it.opponentName })
        assertEquals(2, usage?.maxQuantity)
    }

    @Test
    fun `a sideboard card no matchup uses says so`() = runTest {
        val usage = cardDetails("cardId" to 10L).data().sideboardUsage

        assertEquals(false, usage?.isUsed)
    }

    @Test
    fun `a card outside the deck's sideboard shows no matchups`() = runTest {
        decks.cards.value = mapOf(1L to listOf(TestData.deckCard(10, "In deck", 4, DeckBoard.MAIN)))
        matchups.plans.value = listOf(
            TestData.plan(id = 1, changes = listOf(TestData.change(10, "In deck", SideboardAction.IN, 1))),
        )

        assertNull(cardDetails("cardId" to 10L).data().sideboardUsage)
        assertNull(
            cardDetails("cardId" to 0L, "comboId" to "c", "cardName" to "Missing", "oracleId" to "o-missing")
                .data().sideboardUsage,
        )
    }

    @Test
    fun `a combo card outside the deck is opened by its oracle id`() = runTest {
        val details = cardDetails(
            "cardId" to 0L, "comboId" to "c", "cardName" to "In deck", "oracleId" to "o-missing",
        ).data()

        // The identifier wins over the name.
        assertEquals("Missing", details.card.name)
        assertEquals("o-missing", details.card.oracleId)
        assertEquals("Instant", details.card.typeLine)
        assertEquals("https://img/missing", details.comboImageUrl)
        assertTrue(details.entries.isEmpty())
    }

    @Test
    fun `without an oracle id the combo card is found by its exact name`() = runTest {
        val details = cardDetails("cardId" to 0L, "comboId" to "c", "cardName" to "Missing", "oracleId" to null).data()

        assertEquals("Missing", details.card.name)
    }

    @Test
    fun `an unknown card is reported, never replaced by another one`() = runTest {
        assertEquals(UiState.Error(AppError.NotFound), cardDetails("cardId" to 99L))
        assertEquals(
            UiState.Error(AppError.NotFound),
            cardDetails("cardId" to 0L, "comboId" to "c", "cardName" to "Missing", "oracleId" to "o-unknown"),
        )
    }
}
