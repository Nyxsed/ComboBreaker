package ru.nyxsed.combobreaker.feature.decks.library

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.usecase.FindNewDeckLinkUseCase
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeLinkImportSource
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

class DeckLibraryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDeckRepository()
    private val settings = FakeSettings()

    private fun createViewModel() = DeckLibraryViewModel(
        repository,
        FindNewDeckLinkUseCase(setOf(FakeLinkImportSource()), repository),
        settings,
    )

    private fun DeckLibraryUiState.deckIds() = ((content as UiState.Success).data.decks).map { it.deck.id }

    @Test
    fun `empty library produces Empty state`() = runTest {
        createViewModel().uiState.test {
            assertEquals(UiState.Empty, awaitItem().content)
        }
    }

    @Test
    fun `search and format filter narrow the list`() = runTest {
        repository.summaries.value = listOf(
            TestData.summary(1, "Izzet Murktide", DeckFormat.MODERN),
            TestData.summary(2, "Atraxa", DeckFormat.COMMANDER),
        )
        val viewModel = createViewModel()

        viewModel.uiState.test {
            val initial = awaitItem()
            assertEquals(listOf(1L, 2L), initial.deckIds())
            assertEquals(
                listOf(DeckFormat.MODERN, DeckFormat.COMMANDER),
                (initial.content as UiState.Success).data.availableFormats,
            )

            viewModel.onFormatFilterChange(DeckFormat.COMMANDER)
            assertEquals(listOf(2L), awaitItem().deckIds())

            viewModel.onFormatFilterChange(null)
            awaitItem()
            viewModel.onQueryChange("izz")
            assertEquals(listOf(1L), awaitItem().deckIds())
        }
    }

    @Test
    fun `delete asks for confirmation first`() = runTest {
        val deck = TestData.summary(1)
        repository.summaries.value = listOf(deck)
        val viewModel = createViewModel()

        viewModel.uiState.test {
            awaitItem()
            viewModel.onDeleteRequest(deck)
            assertEquals(deck, awaitItem().deckPendingDeletion)
            assertEquals(emptyList<Long>(), repository.deleted)

            viewModel.onDeleteConfirm()
            assertEquals(listOf(1L), repository.deleted)
            val settled = expectMostRecentItem()
            assertNull(settled.deckPendingDeletion)
            assertEquals(UiState.Empty, settled.content)
        }
    }

    @Test
    fun `delete failure is reported`() = runTest {
        repository.summaries.value = listOf(TestData.summary(1))
        repository.writeFailure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            awaitItem()
            viewModel.onDeleteRequest(TestData.summary(1))
            viewModel.onDeleteConfirm()
            assertEquals(AppError.Storage, expectMostRecentItem().actionError)
        }
    }

    @Test
    fun `storage failure shows error and retry recovers`() = runTest {
        repository.failure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            assertEquals(UiState.Error(AppError.Storage), awaitItem().content)

            repository.failure = null
            repository.summaries.value = listOf(TestData.summary(1))
            viewModel.onRetry()

            // Loading may be conflated by StateFlow, so only the settled state is asserted.
            assertEquals(listOf(1L), expectMostRecentItem().deckIds())
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `the chosen format is saved and restored`() = runTest {
        settings.format.value = DeckFormat.COMMANDER
        repository.summaries.value = listOf(
            TestData.summary(1, "Izzet Murktide", DeckFormat.MODERN),
            TestData.summary(2, "Atraxa", DeckFormat.COMMANDER),
        )

        val viewModel = createViewModel()
        runCurrent()
        viewModel.uiState.test {
            assertEquals(DeckFormat.COMMANDER, expectMostRecentItem().formatFilter)
            viewModel.onFormatFilterChange(DeckFormat.MODERN)
            assertEquals(DeckFormat.MODERN, awaitItem().formatFilter)
            assertEquals(DeckFormat.MODERN, settings.format.value)
        }
    }

    @Test
    fun `adding a deck takes a new link from the clipboard, once`() = runTest {
        val viewModel = createViewModel()
        viewModel.uiState.test {
            awaitItem()

            viewModel.onAddDeck("https://moxfield.com/decks/abc")
            assertEquals(AddDeckRequest("https://moxfield.com/decks/abc"), awaitItem().addDeck)

            // A second tap before the screen opened changes nothing.
            viewModel.onAddDeck("https://moxfield.com/decks/other")
            expectNoEvents()
            viewModel.onAddDeckHandled()
            assertNull(awaitItem().addDeck)

            viewModel.onAddDeck("just some text")
            assertEquals(AddDeckRequest(null), awaitItem().addDeck)
        }
    }

    private class FakeSettings : SettingsDataSource {
        override val settings = MutableStateFlow(AppThemeSettings())
        val format = MutableStateFlow<DeckFormat?>(null)
        override val libraryFormat = format
        override val backgroundRefreshEnabled = MutableStateFlow(true)

        override suspend fun setTheme(theme: AppTheme) = Unit
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun setLibraryFormat(format: DeckFormat?) {
            this.format.value = format
        }
        override suspend fun setBackgroundRefreshEnabled(enabled: Boolean) {
            backgroundRefreshEnabled.value = enabled
        }
    }
}
