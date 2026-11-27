package ru.nyxsed.combobreaker.feature.decks.importdeck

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
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.feature.decks.navigation.ImportDeckRoute
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeLinkImportSource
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

    private fun createViewModel(deckId: Long? = null) =
        ImportDeckViewModel(SavedStateHandle(route = ImportDeckRoute(deckId)), useCase, repository)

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

        val state = ImportDeckViewModel(handle, useCase, repository).uiState.value

        assertTrue(state.isFromClipboard)
        assertEquals("From a link", repository.created.single().name)
        assertEquals(100L, state.result?.deckId)

        // The screen restored after the process died shows the link and imports nothing.
        val restored = ImportDeckViewModel(handle, useCase, repository).uiState.value
        assertFalse(restored.isFromClipboard)
        assertEquals("https://moxfield.com/decks/abc", restored.link)
        assertEquals(1, linkSource.imported.size)
        assertEquals(1, repository.created.size)
    }

    @Test
    fun `a failed clipboard import keeps the link to try again`() = runTest {
        linkSource.failure = AppError.Network
        val handle = SavedStateHandle(route = ImportDeckRoute(clipboardLink = "https://moxfield.com/decks/abc"))

        val viewModel = ImportDeckViewModel(handle, useCase, repository)

        assertEquals(AppError.Network, viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.canSubmit)
        assertTrue(repository.created.isEmpty())
    }
}
