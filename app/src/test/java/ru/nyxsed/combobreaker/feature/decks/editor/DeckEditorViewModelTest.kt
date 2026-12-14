package ru.nyxsed.combobreaker.feature.decks.editor

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.feature.decks.navigation.DeckEditorRoute
import ru.nyxsed.combobreaker.feature.decks.validation.DeckIssue
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/** Robolectric: type-safe navigation arguments are decoded via Android Bundle. */
@RunWith(RobolectricTestRunner::class)
class DeckEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val source = FakeCardDataSource()

    private fun card(id: Long, name: String, quantity: Int, board: DeckBoard = DeckBoard.MAIN, legal: Boolean = true) =
        DeckCard(
            Card(
                id,
                name,
                typeLine = "Instant",
                legalities = mapOf(DeckFormat.MODERN to if (legal) Legality.LEGAL else Legality.BANNED),
            ),
            quantity,
            board,
        )

    private fun editorFor(vararg cards: DeckCard, format: DeckFormat = DeckFormat.MODERN): DeckEditorViewModel {
        decks.decks.value = mapOf(1L to TestData.deck(1, "Burn", format))
        decks.cards.value = mapOf(1L to cards.toList())
        return DeckEditorViewModel(SavedStateHandle(route = DeckEditorRoute(1)), decks, source)
    }

    @Test
    fun `the deck is shown with the check of its format`() = runTest {
        val viewModel = editorFor(card(1, "Opt", 4), card(2, "Mental Misstep", 1, legal = false))

        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals("Burn", state.deckName)
        assertEquals(listOf("Mental Misstep", "Opt"), state.entries.map { it.card.name })
        assertTrue(DeckIssue.NotLegal("Mental Misstep", Legality.BANNED) in state.validation.issues)
        assertFalse(state.isDirty)
    }

    @Test
    fun `a missing deck is an error`() = runTest {
        val viewModel = DeckEditorViewModel(SavedStateHandle(route = DeckEditorRoute(9)), decks, source)

        assertEquals(AppError.NotFound, viewModel.uiState.value.loadError)
    }

    @Test
    fun `copies are added, removed and the check follows`() = runTest {
        val viewModel = editorFor(card(1, "Opt", 4))
        val key = viewModel.uiState.value.entries.single().key

        viewModel.onQuantityChange(key, +1)
        assertEquals(5, viewModel.uiState.value.entries.single().quantity)
        assertTrue(DeckIssue.TooManyCopies("Opt", 5, 4) in viewModel.uiState.value.validation.issues)
        assertTrue(viewModel.uiState.value.isDirty)

        viewModel.onQuantityChange(key, -5)
        assertTrue(viewModel.uiState.value.entries.isEmpty())
    }

    @Test
    fun `a card found by search is added to the chosen section with its data`() = runTest {
        val shock = source.add("Shock", mapOf(DeckFormat.MODERN to Legality.LEGAL))
        val viewModel = editorFor(card(1, "Opt", 4))

        viewModel.onTargetBoardChange(DeckBoard.SIDEBOARD)
        viewModel.onAdd(shock)
        viewModel.onAdd(shock)

        val added = viewModel.uiState.value.entries.single { it.card.name == "Shock" }
        assertEquals(DeckBoard.SIDEBOARD, added.board)
        assertEquals(2, added.quantity)
        assertEquals(shock.data, added.newData)
        assertEquals(2, viewModel.uiState.value.quantityOf(shock))
        assertEquals("id-shock", added.printing.printingId)
    }

    @Test
    fun `a banned card from the search shows up in the check at once`() = runTest {
        val bad = source.add("Mental Misstep", mapOf(DeckFormat.MODERN to Legality.BANNED))
        val viewModel = editorFor(card(1, "Opt", 4))

        viewModel.onAdd(bad)

        assertTrue(DeckIssue.NotLegal("Mental Misstep", Legality.BANNED) in viewModel.uiState.value.validation.issues)
    }

    @Test
    fun `typing searches after a pause and only for cards of the format`() = runTest {
        val shock = source.add("Shock")
        source.searchPages = listOf(listOf(shock))
        val viewModel = editorFor(card(1, "Opt", 4))

        viewModel.onQueryChange("o:\"deals 2\" or o:\"deals 3\"")
        assertEquals(EditorSearch.Loading, viewModel.uiState.value.search)
        assertTrue(source.searches.isEmpty())

        advanceTimeBy(600)

        assertEquals(listOf("(o:\"deals 2\" or o:\"deals 3\") f:modern" to 1), source.searches)
        val results = viewModel.uiState.value.search as EditorSearch.Results
        assertEquals(listOf("Shock"), results.cards.map { it.name })

        viewModel.onOnlyLegalChange(false)
        advanceTimeBy(1)
        assertEquals("o:\"deals 2\" or o:\"deals 3\"" to 1, source.searches.last())
    }

    @Test
    fun `more results are loaded page by page and an empty or failed search is told`() = runTest {
        source.searchPages = listOf(listOf(source.add("Shock")), listOf(source.add("Bolt")))
        val viewModel = editorFor(card(1, "Opt", 4))

        viewModel.onQueryChange("burn")
        viewModel.onSearchNow()
        advanceTimeBy(1)
        assertTrue((viewModel.uiState.value.search as EditorSearch.Results).hasMore)

        viewModel.onLoadMore()
        val results = viewModel.uiState.value.search as EditorSearch.Results
        assertEquals(listOf("Shock", "Bolt"), results.cards.map { it.name })
        assertFalse(results.hasMore)

        source.searchPages = emptyList()
        viewModel.onSearchNow()
        advanceTimeBy(1)
        assertEquals(EditorSearch.NothingFound, viewModel.uiState.value.search)

        source.failure = AppError.InvalidQuery
        viewModel.onSearchNow()
        advanceTimeBy(1)
        assertEquals(EditorSearch.Failed(AppError.InvalidQuery), viewModel.uiState.value.search)

        viewModel.onQueryChange("")
        assertEquals(EditorSearch.Idle, viewModel.uiState.value.search)
    }

    @Test
    fun `saving sends the editable sections with the data of the new cards`() = runTest {
        val shock = source.add("Shock")
        val viewModel = editorFor(card(1, "Opt", 4))
        viewModel.onAdd(shock)

        // A short deck breaks the rules of Modern, so saving it is confirmed.
        viewModel.onSaveRequest()
        viewModel.onSaveConfirm()

        val (deckId, cards, boards) = decks.cardsUpdated.single()
        assertEquals(1L, deckId)
        assertEquals(EDITABLE_BOARDS.toSet(), boards)
        assertEquals(listOf("Opt" to null, "Shock" to shock.data), cards.map { it.cardName to it.cardData })
        assertTrue(viewModel.uiState.value.isSaved)
        assertFalse(viewModel.uiState.value.isDirty)
    }

    @Test
    fun `a main deck card can be marked as never sideboarded out and the mark is saved`() = runTest {
        val viewModel = editorFor(card(1, "Land Grant", 4), card(2, "Pyroblast", 1, DeckBoard.SIDEBOARD))
        val key = viewModel.uiState.value.entries.single { it.card.name == "Land Grant" }.key

        viewModel.onProtectionChange(key, true)

        assertTrue(viewModel.uiState.value.entries.single { it.card.name == "Land Grant" }.isProtected)
        assertTrue(viewModel.uiState.value.isDirty)

        viewModel.onSaveRequest()
        viewModel.onSaveConfirm()

        val saved = decks.cardsUpdated.single().second.associateBy { it.cardName }
        assertEquals(true, saved.getValue("Land Grant").isProtected)
    }

    @Test
    fun `a deck that breaks the rules is saved only after a second confirmation`() = runTest {
        val viewModel = editorFor(card(1, "Opt", 4))
        viewModel.onQuantityChange(viewModel.uiState.value.entries.single().key, +1)

        viewModel.onSaveRequest()
        assertTrue(viewModel.uiState.value.isConfirmingSave)
        assertTrue(decks.cardsUpdated.isEmpty())

        viewModel.onSaveConfirm()
        assertEquals(1, decks.cardsUpdated.size)
        assertTrue(viewModel.uiState.value.isSaved)
    }

    @Test
    fun `a failed save keeps the edits`() = runTest {
        val viewModel = editorFor(card(1, "Opt", 3))
        viewModel.onQuantityChange(viewModel.uiState.value.entries.single().key, +1)
        decks.writeFailure = AppError.Storage

        viewModel.onSaveRequest()
        viewModel.onSaveConfirm()

        assertEquals(AppError.Storage, viewModel.uiState.value.saveError)
        assertTrue(viewModel.uiState.value.isDirty)
        assertFalse(viewModel.uiState.value.isSaved)
    }

    @Test
    fun `leaving with unsaved changes asks first`() = runTest {
        val viewModel = editorFor(card(1, "Opt", 3))
        assertTrue(viewModel.onBackRequest())

        viewModel.onQuantityChange(viewModel.uiState.value.entries.single().key, +1)

        assertFalse(viewModel.onBackRequest())
        assertTrue(viewModel.uiState.value.isConfirmingDiscard)
        viewModel.onDiscardDismiss()
        assertFalse(viewModel.uiState.value.isConfirmingDiscard)
        assertNull(viewModel.uiState.value.saveError)
    }

    @Test
    fun `sections a format has are offered for new cards`() = runTest {
        assertEquals(listOf(DeckBoard.MAIN, DeckBoard.SIDEBOARD), editorFor().uiState.value.boardOptions)
        assertEquals(
            listOf(DeckBoard.MAIN, DeckBoard.SIDEBOARD, DeckBoard.COMMANDER),
            editorFor(format = DeckFormat.COMMANDER).uiState.value.boardOptions,
        )
    }
}
