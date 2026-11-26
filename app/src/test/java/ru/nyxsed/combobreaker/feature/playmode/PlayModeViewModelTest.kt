package ru.nyxsed.combobreaker.feature.playmode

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
import ru.nyxsed.combobreaker.feature.playmode.home.PlayModeUiState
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

    private fun createViewModel() = PlayModeViewModel(decks, ObserveMatchupOverviewsUseCase(decks, matchups))

    private fun seedDecks(activeId: Long? = null) {
        decks.decks.value = (1L..2L).associateWith { TestData.deck(it, isActive = it == activeId) }
        decks.summaries.value = listOf(TestData.summary(1), TestData.summary(2))
        matchups.plans.value = listOf(
            TestData.plan(10, deckId = 1, opponent = "Tron"),
            TestData.plan(20, deckId = 2, opponent = "Elves"),
        )
    }

    private fun PlayModeUiState.home() = (content as UiState.Success).data

    private fun PlayModeUiState.matchupIds() = (home() as PlayHome.ChooseMatchup).matchups.map { it.id }

    @Test
    fun `no decks is the empty state`() = runTest {
        createViewModel().uiState.test {
            assertEquals(UiState.Empty, awaitItem().content)
        }
    }

    @Test
    fun `without an active deck the user chooses one and then sees only its matchups`() = runTest {
        seedDecks()
        val viewModel = createViewModel()

        viewModel.uiState.test {
            val choose = awaitItem().home() as PlayHome.ChooseDeck
            assertEquals(listOf(1L, 2L), choose.decks.map { it.deck.id })

            viewModel.onDeckSelected(2)

            assertEquals(listOf(2L), decks.activated)
            assertEquals(listOf(20L), expectMostRecentItem().matchupIds())
        }
    }

    @Test
    fun `active deck is used automatically and can be switched`() = runTest {
        seedDecks(activeId = 1)
        val viewModel = createViewModel()

        viewModel.uiState.test {
            assertEquals(listOf(10L), awaitItem().matchupIds())

            viewModel.onSwitchDeckRequest()
            assertTrue(awaitItem().isSwitchingDeck)
            viewModel.onDeckSelected(2)

            val switched = expectMostRecentItem()
            assertEquals(false, switched.isSwitchingDeck)
            assertEquals(listOf(20L), switched.matchupIds())
        }
    }

    @Test
    fun `failure to switch deck is reported`() = runTest {
        seedDecks(activeId = 1)
        decks.writeFailure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            awaitItem()
            viewModel.onDeckSelected(2)
            assertEquals(AppError.Storage, awaitItem().actionError)
        }
    }

    @Test
    fun `storage failure is shown and retry recovers`() = runTest {
        seedDecks(activeId = 1)
        decks.failure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            assertEquals(UiState.Error(AppError.Storage), awaitItem().content)
            decks.failure = null
            viewModel.onRetry()
            assertEquals(listOf(10L), expectMostRecentItem().matchupIds())
        }
    }
}
