package ru.nyxsed.combobreaker.feature.playmode

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.playmode.home.PlayHome
import ru.nyxsed.combobreaker.feature.playmode.home.PlayModeViewModel
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

class PlayModeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val matchups = FakeMatchupRepository()

    private fun createViewModel(deckId: Long = 1) = PlayModeViewModel(
        SavedStateHandle(mapOf("deckId" to deckId)),
        decks,
        ObserveMatchupOverviewsUseCase(decks, matchups),
    )

    private fun seedDecks() {
        decks.decks.value = mapOf(1L to TestData.deck(1, isActive = true), 2L to TestData.deck(2, isActive = false))
        matchups.plans.value = listOf(
            TestData.plan(10, deckId = 1, opponent = "Tron"),
            TestData.plan(20, deckId = 2, opponent = "Elves"),
        )
    }

    private fun UiState<PlayHome>.home() = (this as UiState.Success).data

    @Test
    fun `shows the deck of the screen and only its matchups, active or not`() = runTest {
        seedDecks()

        createViewModel(deckId = 2).uiState.test {
            val home = awaitItem().home()
            assertEquals(2L, home.deck.id)
            assertEquals(listOf(20L), home.matchups.map { it.id })
        }
        assertTrue(decks.activated.isEmpty())
    }

    @Test
    fun `a missing deck is NotFound`() = runTest {
        createViewModel(deckId = 42).uiState.test {
            assertEquals(UiState.Error(AppError.NotFound), awaitItem())
        }
    }

    @Test
    fun `storage failure is shown and retry recovers`() = runTest {
        seedDecks()
        decks.failure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            assertEquals(UiState.Error(AppError.Storage), awaitItem())
            decks.failure = null
            viewModel.onRetry()
            assertEquals(listOf(10L), expectMostRecentItem().home().matchups.map { it.id })
        }
    }
}
