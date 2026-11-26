package ru.nyxsed.combobreaker.feature.decks.details

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.decks.navigation.DeckDetailsRoute
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/** Robolectric is used because type-safe navigation arguments are decoded via Android Bundle. */
@RunWith(RobolectricTestRunner::class)
class DeckDetailsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val deckRepository = FakeDeckRepository()
    private val matchupRepository = FakeMatchupRepository()

    private fun createViewModel(deckId: Long) = DeckDetailsViewModel(
        savedStateHandle = SavedStateHandle(route = DeckDetailsRoute(deckId)),
        deckRepository = deckRepository,
        matchupRepository = matchupRepository,
    )

    @Test
    fun `missing deck is reported as NotFound`() = runTest {
        createViewModel(deckId = 42).uiState.test {
            assertEquals(UiState.Error(AppError.NotFound), awaitItem().content)
        }
    }

    @Test
    fun `deck cards are grouped by board in board order`() = runTest {
        val deck = TestData.deck(1)
        deckRepository.decks.value = mapOf(1L to deck)
        deckRepository.cards.value = mapOf(
            1L to listOf(
                TestData.deckCard(1, "Sideboard card", 2, DeckBoard.SIDEBOARD),
                TestData.deckCard(2, "Main card A", 4, DeckBoard.MAIN),
                TestData.deckCard(3, "Main card B", 3, DeckBoard.MAIN),
            ),
        )
        matchupRepository.matchups.value = listOf(TestData.matchup(id = 5, deckId = 1), TestData.matchup(id = 6, deckId = 2))

        createViewModel(deckId = 1).uiState.test {
            val details = (awaitItem().content as UiState.Success).data

            assertEquals(deck, details.deck)
            assertEquals(listOf(DeckBoard.MAIN, DeckBoard.SIDEBOARD), details.boards.map { it.board })
            assertEquals(7, details.boards.first().totalQuantity)
            assertEquals(listOf(5L), details.matchups.map { it.id })
        }
    }

    @Test
    fun `deleting the deck while screen is open turns state into NotFound`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1))

        createViewModel(deckId = 1).uiState.test {
            assert(awaitItem().content is UiState.Success)
            deckRepository.decks.value = emptyMap()
            assertEquals(UiState.Error(AppError.NotFound), awaitItem().content)
        }
    }

    @Test
    fun `notes are edited through a draft and saved`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1).copy(notes = "old"))
        val viewModel = createViewModel(deckId = 1)

        viewModel.uiState.test {
            awaitItem()
            viewModel.onEditNotes()
            assertEquals(NotesDraft("old"), awaitItem().notesDraft)
            viewModel.onNotesDraftChange("new plan")
            awaitItem()
            viewModel.onNotesSave()
            val settled = expectMostRecentItem()
            assertEquals(null, settled.notesDraft)
            assertEquals("new plan", (settled.content as UiState.Success).data.deck.notes)
        }
    }

    @Test
    fun `confirmed delete closes the screen`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1))
        val viewModel = createViewModel(deckId = 1)

        viewModel.uiState.test {
            awaitItem()
            viewModel.onDeleteRequest()
            assert(awaitItem().isConfirmingDelete)
            viewModel.onDeleteConfirm()
            assert(expectMostRecentItem().isDeleted)
            assertEquals(listOf(1L), deckRepository.deleted)
        }
    }
}
