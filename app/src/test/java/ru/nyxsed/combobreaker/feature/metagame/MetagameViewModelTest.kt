package ru.nyxsed.combobreaker.feature.metagame

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMetagameRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

@OptIn(ExperimentalCoroutinesApi::class)
class MetagameViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeMetagameRepository(DeckFormat.PAUPER to "Many Elves")

    /** Keeps a WhileSubscribed state flow active, like the screen does. */
    private fun TestScope.collect(flow: Flow<*>) {
        flow.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
    }

    private fun TestScope.editor(handle: SavedStateHandle = handle(DeckFormat.PAUPER)) =
        MetagameEditorViewModel(handle, repository).also { collect(it.uiState) }

    private fun handle(format: DeckFormat) = SavedStateHandle(mapOf("format" to format.name))

    private val MetagameEditorViewModel.draft: MetagameDraft
        get() = (uiState.value.content as UiState.Success).data

    private val stored: Map<DeckFormat, String> get() = repository.metagames.value.associate { it.format to it.text }

    @Test
    fun `the list has the formats of the decks and the written ones, and offers the rest`() = runTest {
        val decks = FakeDeckRepository()
        decks.summaries.value = listOf(DeckSummary(TestData.deck(1, format = DeckFormat.MODERN), 60, 15, emptyList()))
        val viewModel = MetagameListViewModel(decks, repository)
        collect(viewModel.uiState)

        val list = (viewModel.uiState.value as UiState.Success).data

        assertEquals(listOf(DeckFormat.MODERN, DeckFormat.PAUPER), list.rows.map { it.format })
        assertEquals(listOf(null, "Many Elves"), list.rows.map { it.metagame?.text })
        assertEquals(DeckFormat.entries - DeckFormat.MODERN - DeckFormat.PAUPER, list.otherFormats)
    }

    @Test
    fun `pasted text is added after the written one and stored only on saving`() = runTest {
        val viewModel = editor()
        assertEquals("Many Elves", viewModel.draft.text)
        assertFalse(viewModel.draft.isDirty)

        viewModel.onPaste("  Some Affinity\n")

        assertEquals("Many Elves\n\nSome Affinity", viewModel.draft.text)
        assertTrue(viewModel.draft.isDirty)
        assertEquals("Many Elves", stored[DeckFormat.PAUPER])

        viewModel.onSave()

        assertEquals("Many Elves\n\nSome Affinity", stored[DeckFormat.PAUPER])
        assertTrue(viewModel.uiState.value.isFinished)
    }

    @Test
    fun `saving an empty text removes the metagame of that format only`() = runTest {
        repository.saveMetagame(DeckFormat.MODERN, "Tron")
        val viewModel = editor()

        viewModel.onTextChange("  ")
        viewModel.onSave()

        assertEquals(mapOf(DeckFormat.MODERN to "Tron"), stored)
    }

    @Test
    fun `leaving with changes asks first, and the text survives the process`() = runTest {
        val handle = handle(DeckFormat.PAUPER)
        editor(handle).onTextChange("Faeries")

        val restored = editor(handle)
        assertEquals("Faeries", restored.draft.text)
        restored.onBack()

        assertTrue(restored.uiState.value.isConfirmingDiscard)
        assertFalse(restored.uiState.value.isFinished)
        restored.onDiscardConfirm()
        assertTrue(restored.uiState.value.isFinished)
        assertEquals("Many Elves", stored[DeckFormat.PAUPER])
    }

    @Test
    fun `a failed save keeps the editor open with the text`() = runTest {
        repository.saveError = AppError.Storage
        val viewModel = editor()
        viewModel.onTextChange("Faeries")

        viewModel.onSave()

        assertFalse(viewModel.uiState.value.isFinished)
        assertEquals(AppError.Storage, viewModel.uiState.value.error)
        assertEquals("Faeries", viewModel.draft.text)
    }
}
