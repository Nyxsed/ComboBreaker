package ru.nyxsed.combobreaker.feature.playmode

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.image.ScryfallCardImageSource
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.ObservePlayPlanUseCase
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.playmode.navigation.PlayPlanRoute
import ru.nyxsed.combobreaker.feature.playmode.plan.PlayPlanContent
import ru.nyxsed.combobreaker.feature.playmode.plan.PlayPlanViewModel
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/** Robolectric: type-safe navigation arguments are decoded via Android Bundle. */
@RunWith(RobolectricTestRunner::class)
class PlayPlanViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val matchups = FakeMatchupRepository()

    private fun createViewModel(matchupId: Long = 7) = PlayPlanViewModel(
        SavedStateHandle(route = PlayPlanRoute(1, matchupId)),
        decks,
        ObservePlayPlanUseCase(decks, ObserveMatchupOverviewsUseCase(decks, matchups), ScryfallCardImageSource()),
    )

    @Test
    fun `shows the plan and notices when the deck stops being active`() = runTest {
        decks.decks.value = mapOf(1L to TestData.deck(1, "Elves", isActive = true))
        matchups.plans.value = listOf(TestData.plan(7, opponent = "Tron"))

        createViewModel().uiState.test {
            val content = (awaitItem() as UiState.Success<PlayPlanContent>).data
            assertEquals("Elves" to "Tron", content.deckName to content.plan.matchup.opponentName)
            assertTrue(content.isDeckActive)

            decks.decks.value = mapOf(1L to TestData.deck(1, "Elves", isActive = false))
            assertFalse((awaitItem() as UiState.Success<PlayPlanContent>).data.isDeckActive)
        }
    }

    @Test
    fun `deleted matchup is NotFound`() = runTest {
        decks.decks.value = mapOf(1L to TestData.deck(1, isActive = true))

        createViewModel(matchupId = 99).uiState.test {
            assertEquals(UiState.Error(AppError.NotFound), awaitItem())
        }
    }
}
