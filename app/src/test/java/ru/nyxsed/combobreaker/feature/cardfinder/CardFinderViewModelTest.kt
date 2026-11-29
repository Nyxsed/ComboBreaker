package ru.nyxsed.combobreaker.feature.cardfinder

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.integration.CardImageSource
import ru.nyxsed.combobreaker.core.domain.usecase.CardFinderResult
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardsInOtherDecksUseCase
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.testutil.FakeCardFinderSettingsRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

class CardFinderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val images = object : CardImageSource {
        override fun imageUrls(cardName: String, printing: CardPrinting) = listOf("image:$cardName")
    }

    private val settings = FakeCardFinderSettingsRepository()

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()) = CardFinderViewModel(
        savedState,
        decks,
        FindCardsInOtherDecksUseCase(decks, settings, mainDispatcherRule.dispatcher),
        images,
        settings,
    )

    @Test
    fun `with the format filter only decks of the active deck's format are searched`() = runTest {
        seed(activeId = 1)
        decks.decks.value = decks.decks.value +
            (2L to TestData.deck(2, "Deck B", format = DeckFormat.MODERN)) +
            (1L to TestData.deck(1, "Deck A", format = DeckFormat.PAUPER, isActive = true)) +
            (3L to TestData.deck(3, "Deck C", format = DeckFormat.PAUPER))
        val viewModel = createViewModel()

        viewModel.uiState.test {
            val all = awaitDeck(1)
            assertEquals(listOf("Card X -> Deck B x1"), all.rows())
            assertEquals(2, all.forDeck()!!.otherDeckCount)

            viewModel.onSameFormatOnlyChange(true)
            val filtered = awaitState { it.forDeck()?.sameFormatOnly == true }
            assertTrue(filtered.rows().isEmpty())
            assertEquals(1, filtered.forDeck()!!.otherDeckCount)
            assertTrue(filtered.forDeck()!!.hasOtherDecks)

            viewModel.onSameFormatOnlyChange(false)
            assertEquals(listOf("Card X -> Deck B x1"), awaitState { it.forDeck()?.sameFormatOnly == false }.rows())
        }
    }

    /** Deck A has X and B, deck B has X; deck C has neither. */
    private fun seed(activeId: Long? = null) {
        val names = mapOf(1L to "Deck A", 2L to "Deck B", 3L to "Deck C")
        decks.decks.value = names.mapValues { (id, name) -> TestData.deck(id, name, isActive = id == activeId) }
        decks.summaries.value = names.map { (id, name) -> TestData.summary(id, name) }
        decks.cards.value = mapOf(
            1L to listOf(
                TestData.deckCard(10, "Card X", 2, DeckBoard.MAIN),
                TestData.deckCard(11, "Card B", 1, DeckBoard.MAIN),
            ),
            2L to listOf(TestData.deckCard(10, "Card X", 1, DeckBoard.MAIN)),
            3L to listOf(TestData.deckCard(12, "Card C", 4, DeckBoard.MAIN)),
        )
    }

    /** Skips intermediate states. */
    private suspend fun ReceiveTurbine<CardFinderUiState>.awaitState(
        predicate: (CardFinderUiState) -> Boolean,
    ): CardFinderUiState {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }

    private fun CardFinderUiState.data() = (content as? UiState.Success)?.data

    private fun CardFinderUiState.forDeck() = data()?.result as? CardFinderResult.ForDeck

    private suspend fun ReceiveTurbine<CardFinderUiState>.awaitDeck(deckId: Long) =
        awaitState { it.forDeck()?.deckId == deckId }

    /** "Card X -> Deck B x1". */
    private fun CardFinderUiState.rows() = data()!!.items.flatMap { item ->
        item.match.otherDecks.map { "${item.match.name} -> ${it.deckName} x${it.locations.single().quantity}" }
    }

    @Test
    fun `an empty library is the empty state`() = runTest {
        createViewModel().uiState.test {
            awaitState { it.content == UiState.Empty }
        }
    }

    @Test
    fun `without an active deck the user chooses one and switching recalculates`() = runTest {
        seed()
        val viewModel = createViewModel()

        viewModel.uiState.test {
            val choose = awaitState { it.data()?.result == CardFinderResult.NoActiveDeck }
            assertEquals(3, choose.data()!!.decks.size)
            assertTrue(choose.data()!!.items.isEmpty())

            viewModel.onDeckSelected(1)
            val first = awaitDeck(1)
            assertEquals(listOf("Card X -> Deck B x1"), first.rows())
            assertEquals(listOf("image:Card X"), first.data()!!.items.single().imageUrls)
            assertEquals(2, first.forDeck()!!.otherDeckCount)

            viewModel.onSwitchDeckRequest()
            awaitState { it.isSwitchingDeck }
            viewModel.onDeckSelected(2)
            val second = awaitState { it.forDeck()?.deckId == 2L && !it.isSwitchingDeck }
            assertEquals(listOf("Card X -> Deck A x2"), second.rows())

            viewModel.onDeckSelected(3)
            assertTrue(awaitDeck(3).rows().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(1L, 2L, 3L), decks.activated)
    }

    @Test
    fun `results follow changes of the saved decks`() = runTest {
        seed(activeId = 1)

        createViewModel().uiState.test {
            assertEquals(listOf("Card X -> Deck B x1"), awaitDeck(1).rows())

            // Another deck gets a card of the active one.
            decks.cards.update { it + (3L to listOf(TestData.deckCard(11, "Card B", 3, DeckBoard.SIDEBOARD))) }
            assertEquals(
                listOf("Card B -> Deck C x3", "Card X -> Deck B x1"),
                awaitState { it.rows().size == 2 }.rows(),
            )

            // That deck is deleted.
            decks.decks.update { it - 3L }
            assertEquals(listOf("Card X -> Deck B x1"), awaitState { it.rows().size == 1 }.rows())

            // The active deck loses the card.
            decks.cards.update { it + (1L to emptyList()) }
            val empty = awaitState { it.rows().isEmpty() }
            assertEquals(false, empty.forDeck()!!.hasCards)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the view can be switched and is remembered`() = runTest {
        seed(activeId = 1)
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedState)

        viewModel.uiState.test {
            assertEquals(CardFinderViewMode.BY_CARD, awaitDeck(1).viewMode)

            viewModel.onViewModeSelected(CardFinderViewMode.BY_DECK)
            val byDeck = awaitState { it.viewMode == CardFinderViewMode.BY_DECK }
            val group = byDeck.data()!!.deckGroups.single()
            assertEquals("Deck B", group.deckName)
            assertEquals(listOf("Card X"), group.cards.map { it.match.name })
            cancelAndIgnoreRemainingEvents()
        }

        // Like after the app was closed by the system and opened again.
        createViewModel(savedState).uiState.test {
            assertEquals(CardFinderViewMode.BY_DECK, awaitDeck(1).viewMode)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a read error can be retried`() = runTest {
        seed(activeId = 1)
        decks.failure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            awaitState { it.content is UiState.Error }

            decks.failure = null
            viewModel.onRetry()
            awaitDeck(1)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failure to activate a deck is reported once`() = runTest {
        seed()
        decks.writeFailure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            viewModel.onDeckSelected(1)
            awaitState { it.actionError == AppError.Storage }

            viewModel.onActionErrorShown()
            awaitState { it.actionError == null }
            cancelAndIgnoreRemainingEvents()
        }
    }
}
