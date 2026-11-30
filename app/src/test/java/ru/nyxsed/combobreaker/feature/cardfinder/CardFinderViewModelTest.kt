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
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardsInOtherDecksUseCase
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.UiState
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

    private fun createViewModel(
        deckId: Long = 1,
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = CardFinderViewModel(
        savedState.apply { set("deckId", deckId) },
        decks,
        FindCardsInOtherDecksUseCase(decks, settings, mainDispatcherRule.dispatcher),
        images,
        settings,
    )

    @Test
    fun `with the format filter only decks of the deck's own format are searched`() = runTest {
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

    @Test
    fun `without basic lands they are not searched, Snow-Covered ones included`() = runTest {
        seed(activeId = 1)
        val lands = listOf("Forest", "Snow-Covered Island").mapIndexed { index, name ->
            TestData.deckCard(20L + index, name, 5, DeckBoard.MAIN)
        }
        decks.cards.update { it + (1L to it.getValue(1L) + lands) + (2L to it.getValue(2L) + lands) }
        val viewModel = createViewModel()

        viewModel.uiState.test {
            assertEquals(
                listOf("Card X -> Deck B x1", "Forest -> Deck B x5", "Snow-Covered Island -> Deck B x5"),
                awaitDeck(1).rows(),
            )

            viewModel.onIncludeBasicLandsChange(false)
            val filtered = awaitState { it.forDeck()?.includeBasicLands == false }
            assertEquals(listOf("Card X -> Deck B x1"), filtered.rows())
            cancelAndIgnoreRemainingEvents()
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

    private fun CardFinderUiState.forDeck() = data()?.result

    private suspend fun ReceiveTurbine<CardFinderUiState>.awaitDeck(deckId: Long) =
        awaitState { it.forDeck()?.deckId == deckId }

    /** "Card X -> Deck B x1". */
    private fun CardFinderUiState.rows() = data()!!.items.flatMap { item ->
        item.match.otherDecks.map { "${item.match.name} -> ${it.deckName} x${it.locations.single().quantity}" }
    }

    @Test
    fun `a missing deck is NotFound`() = runTest {
        createViewModel(deckId = 42).uiState.test {
            awaitState { it.content == UiState.Error(AppError.NotFound) }
        }
    }

    @Test
    fun `the deck of the page is searched, whichever deck is active`() = runTest {
        seed(activeId = 3)

        createViewModel(deckId = 2).uiState.test {
            val state = awaitDeck(2)
            assertEquals(listOf("Card X -> Deck A x2"), state.rows())
            assertEquals(listOf("image:Card X"), state.data()!!.items.single().imageUrls)
            assertEquals(2, state.forDeck()!!.otherDeckCount)
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(decks.activated.isEmpty())
    }

    @Test
    fun `results follow changes of the saved decks`() = runTest {
        seed(activeId = 1)

        createViewModel().uiState.test {
            assertEquals(listOf("Card X -> Deck B x1"), awaitDeck(1).rows())

            // Another deck gets a card of this one.
            decks.cards.update { it + (3L to listOf(TestData.deckCard(11, "Card B", 3, DeckBoard.SIDEBOARD))) }
            assertEquals(
                listOf("Card B -> Deck C x3", "Card X -> Deck B x1"),
                awaitState { it.rows().size == 2 }.rows(),
            )

            // That deck is deleted.
            decks.decks.update { it - 3L }
            assertEquals(listOf("Card X -> Deck B x1"), awaitState { it.rows().size == 1 }.rows())

            // This deck loses the card.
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
        val viewModel = createViewModel(savedState = savedState)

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
        createViewModel(savedState = savedState).uiState.test {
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
    fun `a filter that cannot be saved is reported once`() = runTest {
        seed()
        settings.writeFailure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            viewModel.onSameFormatOnlyChange(true)
            awaitState { it.actionError == AppError.Storage }

            viewModel.onActionErrorShown()
            awaitState { it.actionError == null }
            cancelAndIgnoreRemainingEvents()
        }
    }
}
