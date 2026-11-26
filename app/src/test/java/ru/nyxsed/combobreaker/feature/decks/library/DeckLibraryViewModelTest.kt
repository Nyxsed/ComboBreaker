package ru.nyxsed.combobreaker.feature.decks.library

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

class DeckLibraryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDeckRepository()

    @Test
    fun `empty library produces Empty state`() = runTest {
        val viewModel = DeckLibraryViewModel(repository)

        viewModel.uiState.test {
            assertEquals(UiState.Empty, awaitItem())
        }
    }

    @Test
    fun `decks are shown and updated`() = runTest {
        val viewModel = DeckLibraryViewModel(repository)

        viewModel.uiState.test {
            assertEquals(UiState.Empty, awaitItem())
            val decks = listOf(TestData.summary(1), TestData.summary(2))
            repository.summaries.value = decks
            assertEquals(UiState.Success(decks), awaitItem())
        }
    }

    @Test
    fun `storage failure shows error and retry recovers`() = runTest {
        repository.failure = AppError.Storage
        val viewModel = DeckLibraryViewModel(repository)

        viewModel.uiState.test {
            assertEquals(UiState.Error(AppError.Storage), awaitItem())

            repository.failure = null
            repository.summaries.value = listOf(TestData.summary(1))
            viewModel.onRetry()

            // Loading may be conflated by StateFlow, so only the settled state is asserted.
            assertEquals(UiState.Success(listOf(TestData.summary(1))), expectMostRecentItem())
        }
    }
}
