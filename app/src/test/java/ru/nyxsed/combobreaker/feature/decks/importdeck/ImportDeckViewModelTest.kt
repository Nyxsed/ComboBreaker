package ru.nyxsed.combobreaker.feature.decks.importdeck

import ru.nyxsed.combobreaker.core.model.DeckBoard
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.importer.text.TextDeckImportSource
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.usecase.ImportDeckUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshDeckCardDataUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.feature.decks.navigation.ImportDeckRoute
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeLinkImportSource
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource
import ru.nyxsed.combobreaker.testutil.FakeCardRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/** Robolectric: type-safe navigation arguments are decoded via Android Bundle. */
@RunWith(RobolectricTestRunner::class)
class ImportDeckViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDeckRepository()
    private val linkSource = FakeLinkImportSource()
    private val useCase = ImportDeckUseCase(
        setOf(TextDeckImportSource(TestData.CLOCK), linkSource),
        repository,
        ObserveMatchupOverviewsUseCase(repository, FakeMatchupRepository()),
    )

    private val cardData = FakeCardDataSource()
    private val refresh = RefreshDeckCardDataUseCase(repository, FakeCardRepository(), cardData)

    private fun createViewModel(deckId: Long? = null) =
        ImportDeckViewModel(SavedStateHandle(route = ImportDeckRoute(deckId)), useCase, refresh, repository)

    @Test
    fun `text import creates a deck and exposes warnings`() = runTest {
        val viewModel = createViewModel()
        viewModel.onModeChange(ImportInputKind.TEXT)
        viewModel.onTextChange("4 Opt\nnot a card")
        viewModel.onNameChange("Tempo")
        viewModel.onFormatChange(DeckFormat.PIONEER)

        viewModel.onSubmit()

        val state = viewModel.uiState.value
        assertFalse(state.isImporting)
        assertEquals(100L, state.result?.deckId)
        assertEquals(listOf(ImportWarning.UnrecognizedLines(listOf("not a card"))), state.result?.warnings)
        assertEquals("Tempo", repository.created.single().name)
        assertEquals(DeckFormat.PIONEER, repository.created.single().format)
    }

    @Test
    fun `errors are shown and cleared on edit`() = runTest {
        val viewModel = createViewModel()
        viewModel.onModeChange(ImportInputKind.TEXT)
        viewModel.onTextChange("nothing useful here")
        viewModel.onNameChange("X")

        viewModel.onSubmit()
        assertEquals(AppError.EmptyDeckList, viewModel.uiState.value.error)

        viewModel.onTextChange("1 Opt")
        assertEquals(null, viewModel.uiState.value.error)
    }

    @Test
    fun `submit is disabled without input`() {
        val viewModel = createViewModel()
        assertFalse(viewModel.uiState.value.canSubmit)
        viewModel.onLinkChange("https://moxfield.com/decks/a")
        assertTrue(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun `re-import prefills from the deck and locks the mode to its source`() = runTest {
        repository.decks.value = mapOf(
            5L to TestData.deck(5, "Omnath", DeckFormat.COMMANDER).copy(
                source = DeckSource(DeckSourceType.MOXFIELD, externalUrl = "https://moxfield.com/decks/abc"),
            ),
        )

        val viewModel = createViewModel(deckId = 5)
        viewModel.onModeChange(ImportInputKind.TEXT)

        val state = viewModel.uiState.value
        assertTrue(state.isUpdate)
        assertEquals(ImportInputKind.LINK, state.mode)
        assertEquals("https://moxfield.com/decks/abc", state.link)
        assertEquals("Omnath", state.name)
        assertEquals(DeckFormat.COMMANDER, state.format)
    }

    @Test
    fun `re-import of a deleted deck shows NotFound`() = runTest {
        val viewModel = createViewModel(deckId = 404)

        assertEquals(AppError.NotFound, viewModel.uiState.value.loadError)
        assertFalse(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun `a link from the clipboard is imported by itself, only once`() = runTest {
        val handle = SavedStateHandle(route = ImportDeckRoute(clipboardLink = "https://moxfield.com/decks/abc"))

        val state = ImportDeckViewModel(handle, useCase, refresh, repository).uiState.value

        assertTrue(state.isFromClipboard)
        assertEquals("From a link", repository.created.single().name)
        assertEquals(100L, state.result?.deckId)

        // The screen restored after the process died shows the link and imports nothing.
        val restored = ImportDeckViewModel(handle, useCase, refresh, repository).uiState.value
        assertFalse(restored.isFromClipboard)
        assertEquals("https://moxfield.com/decks/abc", restored.link)
        assertEquals(1, linkSource.imported.size)
        assertEquals(1, repository.created.size)
    }

    @Test
    fun `a failed clipboard import keeps the link to try again`() = runTest {
        linkSource.failure = AppError.Network
        val handle = SavedStateHandle(route = ImportDeckRoute(clipboardLink = "https://moxfield.com/decks/abc"))

        val viewModel = ImportDeckViewModel(handle, useCase, refresh, repository)

        assertEquals(AppError.Network, viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.canSubmit)
        assertTrue(repository.created.isEmpty())
    }

    private fun moxfieldDeck(id: Long) = TestData.deck(id, "Burn", DeckFormat.PAUPER).copy(
        source = DeckSource(DeckSourceType.MOXFIELD, externalUrl = "https://moxfield.com/decks/abc"),
    )

    @Test
    fun `an update is saved only after the user has seen what it changes`() = runTest {
        repository.decks.value = mapOf(5L to moxfieldDeck(5))
        repository.cards.value = mapOf(5L to listOf(TestData.deckCard(1, "Island", 20, DeckBoard.MAIN)))
        val viewModel = createViewModel(deckId = 5)

        viewModel.onSubmit()

        val diff = viewModel.uiState.value.pendingDiff!!
        assertEquals(listOf("Opt"), diff.added.map { it.cardName })
        assertEquals(listOf("Island"), diff.removed.map { it.cardName })
        assertTrue(repository.updated.isEmpty())
        assertEquals(null, viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.isImporting)

        viewModel.onUpdateConfirm()

        assertEquals(5L, repository.updated.single().first)
        assertEquals(5L, viewModel.uiState.value.result?.deckId)
        assertEquals(null, viewModel.uiState.value.pendingDiff)
    }

    @Test
    fun `declining the update leaves the deck as it was`() = runTest {
        repository.decks.value = mapOf(5L to moxfieldDeck(5))
        repository.cards.value = mapOf(5L to listOf(TestData.deckCard(1, "Island", 20, DeckBoard.MAIN)))
        val viewModel = createViewModel(deckId = 5)
        viewModel.onSubmit()

        viewModel.onUpdateDismiss()

        assertEquals(null, viewModel.uiState.value.pendingDiff)
        assertTrue(repository.updated.isEmpty())
        assertTrue(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun `an update that changes no card is saved at once and says so`() = runTest {
        repository.decks.value = mapOf(5L to moxfieldDeck(5).copy(name = "From a link"))
        repository.cards.value = mapOf(5L to listOf(TestData.deckCard(1, "Opt", 4, DeckBoard.MAIN)))
        val viewModel = createViewModel(deckId = 5)

        viewModel.onSubmit()

        assertEquals(null, viewModel.uiState.value.pendingDiff)
        assertEquals(5L, repository.updated.single().first)
        assertTrue(viewModel.uiState.value.result!!.isUnchanged)
    }

    @Test
    fun `cards Scryfall does not know are reported after the import`() = runTest {
        repository.cards.value = mapOf(100L to listOf(TestData.deckCard(1, "Optt", 4, DeckBoard.MAIN)))
        val viewModel = createViewModel()
        viewModel.onLinkChange("https://moxfield.com/decks/abc")

        viewModel.onSubmit()

        assertEquals(listOf(ImportWarning.CardsNotFound(listOf("Optt"))), viewModel.uiState.value.result?.warnings)
        assertTrue(viewModel.uiState.value.result!!.needsAttention)
    }

    @Test
    fun `an import without Scryfall still succeeds and tells that the data is missing`() = runTest {
        repository.cards.value = mapOf(100L to listOf(TestData.deckCard(1, "Opt", 4, DeckBoard.MAIN)))
        cardData.failure = AppError.Network
        val viewModel = createViewModel()
        viewModel.onLinkChange("https://moxfield.com/decks/abc")

        viewModel.onSubmit()

        assertEquals(100L, viewModel.uiState.value.result?.deckId)
        assertEquals(listOf(ImportWarning.CardDataUnavailable), viewModel.uiState.value.result?.warnings)
        assertEquals("From a link", repository.created.single().name)
    }
}
