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
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.playmode.navigation.PlayPlanRoute
import ru.nyxsed.combobreaker.feature.playmode.plan.PlayPlanContent
import ru.nyxsed.combobreaker.feature.playmode.plan.PlayPlanViewModel
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchGameRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupCommentRepository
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

    private val comments = FakeMatchupCommentRepository()
    private val games = FakeMatchGameRepository()

    private fun createViewModel(
        matchupId: Long = 7,
        handle: SavedStateHandle = SavedStateHandle(route = PlayPlanRoute(1, matchupId)),
    ) = PlayPlanViewModel(
        handle,
        decks,
        ObservePlayPlanUseCase(decks, ObserveMatchupOverviewsUseCase(decks, matchups), ScryfallCardImageSource()),
        comments,
        games,
    )

    @Test
    fun `a comment is added to this matchup and the field is cleared`() = runTest {
        val viewModel = createViewModel()

        viewModel.onCommentChange("  ")
        viewModel.onCommentAdd()
        assertTrue(comments.comments.value.isEmpty())

        viewModel.onCommentChange("The advice helped")
        viewModel.onCommentAdd()

        assertEquals(listOf(7L to "The advice helped"), comments.comments.value.map { it.matchupId to it.text })
        assertEquals("", viewModel.commentDraft.value)
        assertTrue(viewModel.commentForm.value.isAdded)
        viewModel.onCommentMessageShown()
        assertFalse(viewModel.commentForm.value.isAdded)
    }

    @Test
    fun `a comment that cannot be saved stays in the field, also after a restart`() = runTest {
        val handle = SavedStateHandle(route = PlayPlanRoute(1, 7))
        val viewModel = createViewModel(handle = handle)
        comments.writeFailure = AppError.Unknown

        viewModel.onCommentChange("Cut two Bolts")
        viewModel.onCommentAdd()

        assertEquals(AppError.Unknown, viewModel.commentForm.value.error)
        assertEquals("Cut two Bolts", createViewModel(handle = handle).commentDraft.value)
    }

    @Test
    fun `shows the plan with the name of its deck`() = runTest {
        decks.decks.value = mapOf(1L to TestData.deck(1, "Elves"))
        matchups.plans.value = listOf(TestData.plan(7, opponent = "Tron"))

        createViewModel().uiState.test {
            val content = (awaitItem() as UiState.Success<PlayPlanContent>).data
            assertEquals("Elves" to "Tron", content.deckName to content.plan.matchup.opponentName)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleted matchup is NotFound`() = runTest {
        decks.decks.value = mapOf(1L to TestData.deck(1))

        createViewModel(matchupId = 99).uiState.test {
            assertEquals(UiState.Error(AppError.NotFound), awaitItem())
        }
    }

    @Test
    fun `a game is added with parsed seen cards and can be deleted`() = runTest {
        val viewModel = createViewModel()

        viewModel.onAddGame(
            result = GameResult.WIN,
            playOrder = PlayOrder.ON_THE_DRAW,
            seenCardsText = "  Relic of Progenitus \n\nrelic of progenitus\nBojuka Bog",
        )

        assertEquals(1, games.games.value.size)
        val game = games.games.value.single()
        assertEquals(1, game.gameNumber)
        assertEquals(listOf("Relic of Progenitus", "Bojuka Bog"), game.seenCards)
        assertTrue(viewModel.gameForm.value.isSaved)
        viewModel.onGameMessageShown()
        assertFalse(viewModel.gameForm.value.isSaved)

        viewModel.onDeleteGame(game.id)
        assertTrue(games.games.value.isEmpty())
        assertTrue(viewModel.gameForm.value.isDeleted)
    }

    @Test
    fun `a game record is edited in place and reports the update`() = runTest {
        val viewModel = createViewModel()
        viewModel.onAddGame(GameResult.WIN, PlayOrder.ON_THE_PLAY, "")
        viewModel.onGameMessageShown()
        val game = games.games.value.single()

        viewModel.onUpdateGame(
            gameId = game.id,
            result = GameResult.LOSS,
            playOrder = PlayOrder.ON_THE_DRAW,
            seenCardsText = "Relic of Progenitus\nBojuka Bog",
        )

        val edited = games.games.value.single()
        assertEquals(game.id, edited.id)
        assertEquals(game.gameNumber, edited.gameNumber)
        assertEquals(GameResult.LOSS, edited.result)
        assertEquals(PlayOrder.ON_THE_DRAW, edited.playOrder)
        assertEquals(listOf("Relic of Progenitus", "Bojuka Bog"), edited.seenCards)
        assertTrue(viewModel.gameForm.value.isUpdated)
        viewModel.onGameMessageShown()
        assertFalse(viewModel.gameForm.value.isUpdated)
    }

    @Test
    fun `editing a missing game is reported as an error`() = runTest {
        val viewModel = createViewModel()

        viewModel.onUpdateGame(99, GameResult.WIN, PlayOrder.ON_THE_PLAY, "")

        assertEquals(AppError.NotFound, viewModel.gameForm.value.error)
    }

    @Test
    fun `a game that cannot be saved is reported`() = runTest {
        val viewModel = createViewModel()
        games.writeFailure = AppError.Storage

        viewModel.onAddGame(
            result = GameResult.LOSS,
            playOrder = PlayOrder.ON_THE_PLAY,
            seenCardsText = "",
        )

        assertEquals(AppError.Storage, viewModel.gameForm.value.error)
        assertTrue(games.games.value.isEmpty())
    }
}
