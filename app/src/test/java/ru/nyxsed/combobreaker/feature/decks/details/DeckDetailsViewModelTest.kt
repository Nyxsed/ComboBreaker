package ru.nyxsed.combobreaker.feature.decks.details

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import ru.nyxsed.combobreaker.testutil.testAiJobs
import ru.nyxsed.combobreaker.core.model.PlayOrder
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import app.cash.turbine.test
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.usecase.ImportDeckUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshCardDataUseCase
import ru.nyxsed.combobreaker.core.domain.undo.PendingDeletionManager
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.decks.navigation.DeckDetailsRoute
import ru.nyxsed.combobreaker.testutil.FakeAiMatchupRepository
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource
import ru.nyxsed.combobreaker.testutil.FakeCardRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/** Robolectric is used because type-safe navigation arguments are decoded via Android Bundle. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DeckDetailsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val deckRepository = FakeDeckRepository()
    private val matchupRepository = FakeMatchupRepository()
    private lateinit var deletions: PendingDeletionManager

    private fun TestScope.createViewModel(deckId: Long): DeckDetailsViewModel {
        deletions = PendingDeletionManager(backgroundScope)
        return DeckDetailsViewModel(
            savedStateHandle = SavedStateHandle(route = DeckDetailsRoute(deckId)),
            deckRepository = deckRepository,
            matchupRepository = matchupRepository,
            observeMatchupOverviews = ObserveMatchupOverviewsUseCase(deckRepository, matchupRepository),
            aiMatchupRepository = FakeAiMatchupRepository(),
            jobs = testAiJobs(CoroutineScope(Dispatchers.Unconfined)),
            importDeck = ImportDeckUseCase(
                emptySet(),
                deckRepository,
                ObserveMatchupOverviewsUseCase(deckRepository, matchupRepository),
            ),
            refreshCardData = RefreshCardDataUseCase(deckRepository, FakeCardRepository(), FakeCardDataSource()),
            pendingDeletions = deletions,
        )
    }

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
        matchupRepository.plans.value = listOf(TestData.plan(id = 5, deckId = 1), TestData.plan(id = 6, deckId = 2))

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
    fun `matchups are searched by opponent name and flagged against the current deck`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1))
        deckRepository.cards.value = mapOf(1L to listOf(TestData.deckCard(1, "Pyroblast", 2, DeckBoard.SIDEBOARD)))
        matchupRepository.plans.value = listOf(
            TestData.plan(5, opponent = "Blue Tron", notes = "keep up Pyroblast",
                changes = listOf(TestData.change(1, "Pyroblast", SideboardAction.IN, 2))),
            TestData.plan(6, opponent = "Elves",
                changes = listOf(TestData.change(1, "Pyroblast", SideboardAction.IN, 3))),
        )
        val viewModel = createViewModel(deckId = 1)

        viewModel.uiState.test {
            val initial = awaitItem()
            assertEquals(listOf(5L, 6L), initial.visibleMatchups.map { it.id })
            assertEquals(listOf(false, true), initial.visibleMatchups.map { it.needsReview })
            assertEquals(listOf(true, false), initial.visibleMatchups.map { it.hasNotes })
            assertEquals(2, initial.visibleMatchups.first().validation.totalIn(PlayOrder.ON_THE_PLAY))

            viewModel.onMatchupQueryChange("tron")
            assertEquals(listOf(5L), awaitItem().visibleMatchups.map { it.id })
        }
    }

    @Test
    fun `sideboard summary uses all matchups regardless of the search`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1))
        deckRepository.cards.value = mapOf(
            1L to listOf(
                TestData.deckCard(1, "Lightning Bolt", 4, DeckBoard.MAIN),
                TestData.deckCard(2, "Pyroblast", 2, DeckBoard.SIDEBOARD),
                TestData.deckCard(3, "Hydroblast", 2, DeckBoard.SIDEBOARD),
            ),
        )
        matchupRepository.plans.value = listOf(
            TestData.plan(
                id = 5,
                opponent = "Blue Tron",
                changes = listOf(
                    TestData.change(2, "Pyroblast", SideboardAction.IN, 2, matchupId = 5),
                    TestData.change(1, "Lightning Bolt", SideboardAction.OUT, 2, matchupId = 5),
                ),
            ),
            TestData.plan(id = 6, opponent = "Elves"),
        )
        val viewModel = createViewModel(deckId = 1)

        viewModel.uiState.test {
            val summary = (awaitItem().content as UiState.Success).data.sideboardSummary
            assertEquals(listOf("Pyroblast" to 1), summary.broughtIn.map { it.name to it.matchupCount })
            assertEquals(listOf("Lightning Bolt" to 1), summary.takenOut.map { it.name to it.matchupCount })
            assertEquals(listOf("Hydroblast" to 0), summary.unused.map { it.name to it.matchupCount })

            viewModel.onMatchupQueryChange("Elves")
            val filtered = (expectMostRecentItem().content as UiState.Success).data.sideboardSummary
            assertEquals(summary, filtered)
        }
    }

    @Test
    fun `face card picker chooses a card manually and can return to automatic choice`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1).copy(faceCardIds = listOf(2L)))
        val viewModel = createViewModel(deckId = 1)

        viewModel.uiState.test {
            assert(!awaitItem().isPickingFaceCard)

            viewModel.onFaceCardRequest()
            assert(awaitItem().isPickingFaceCard)

            viewModel.onFaceCardDismiss()
            assert(!awaitItem().isPickingFaceCard)

            viewModel.onFaceCardRequest()
            assert(awaitItem().isPickingFaceCard)
            viewModel.onFaceCardChoose(5L)
            val chosen = expectMostRecentItem()
            assert(!chosen.isPickingFaceCard)
            assertEquals(listOf(1L to 5L), deckRepository.faceCardChanges)

            viewModel.onFaceCardRequest()
            assert(awaitItem().isPickingFaceCard)
            viewModel.onFaceCardChoose(null)
            val automatic = expectMostRecentItem()
            assert(!automatic.isPickingFaceCard)
            assertEquals(listOf(1L to 5L, 1L to null), deckRepository.faceCardChanges)
        }
    }

    @Test
    fun `matchup copy and confirmed delete waits for undo window`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1))
        matchupRepository.plans.value = listOf(TestData.plan(5, opponent = "Tron"))
        val viewModel = createViewModel(deckId = 1)
        val scheduler = testScheduler

        viewModel.uiState.test {
            val overview = awaitItem().visibleMatchups.single()

            viewModel.onCopyMatchup(overview, "Tron (copy)")
            assertEquals(listOf(5L to "Tron (copy)"), matchupRepository.copied)

            viewModel.onDeleteMatchupRequest(overview)
            assertEquals(overview, expectMostRecentItem().matchupPendingDeletion)
            assertEquals(emptyList<Long>(), matchupRepository.deleted)
            viewModel.onDeleteMatchupConfirm()
            val pending = expectMostRecentItem()
            assertEquals(5L, pending.undoDeletion?.matchupId)
            assertEquals(emptyList<Long>(), pending.visibleMatchups.map { it.id })
            assertEquals(emptyList<Long>(), matchupRepository.deleted)

            scheduler.advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS + 1)
            scheduler.runCurrent()
            assertEquals(listOf(5L), matchupRepository.deleted)
            assert(expectMostRecentItem().undoDeletion == null)
        }
    }

    @Test
    fun `matchup deletion can be undone and selected is cleared`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1))
        matchupRepository.plans.value = listOf(TestData.plan(5, opponent = "Tron"))
        val viewModel = createViewModel(deckId = 1)
        val scheduler = testScheduler

        viewModel.uiState.test {
            val overview = awaitItem().visibleMatchups.single()
            viewModel.onMatchupToggleSelect(5)
            viewModel.onDeleteMatchupConfirm()
            // Nothing pending yet: the confirm dialog was never opened.
            assertEquals(emptyList<Long>(), matchupRepository.deleted)

            viewModel.onDeleteMatchupRequest(overview)
            viewModel.onDeleteMatchupConfirm()
            val pending = expectMostRecentItem()
            assertEquals(emptySet<Long>(), pending.selectedMatchups)
            assertEquals(5L, pending.undoDeletion?.matchupId)

            viewModel.onDeleteMatchupUndo(pending.undoDeletion!!.id)
            val restored = expectMostRecentItem()
            assertEquals(listOf(5L), restored.visibleMatchups.map { it.id })
            assert(restored.undoDeletion == null)

            scheduler.advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS + 1)
            scheduler.runCurrent()
            assertEquals(emptyList<Long>(), matchupRepository.deleted)
        }
    }

    @Test
    fun `confirmed delete closes the screen and schedules the deck deletion`() = runTest {
        deckRepository.decks.value = mapOf(1L to TestData.deck(1))
        val viewModel = createViewModel(deckId = 1)
        val scheduler = testScheduler

        viewModel.uiState.test {
            awaitItem()
            viewModel.onDeleteRequest()
            assert(awaitItem().isConfirmingDelete)
            viewModel.onDeleteConfirm()
            assert(expectMostRecentItem().isDeleted)
            assertEquals(emptyList<Long>(), deckRepository.deleted)

            scheduler.advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS + 1)
            scheduler.runCurrent()
            assertEquals(listOf(1L), deckRepository.deleted)
        }
    }
}
