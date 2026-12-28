package ru.nyxsed.combobreaker.feature.matchups.editor

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.testing.invoke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.domain.undo.PendingDeletionManager
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.model.SideboardAction.IN
import ru.nyxsed.combobreaker.core.model.SideboardAction.OUT
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.matchups.navigation.MatchupEditorRoute
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.PendingAiDraftStore
import ru.nyxsed.combobreaker.testutil.FakeAiMatchupRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupCommentRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.FakeMetagameRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/** Robolectric: type-safe navigation arguments are decoded via Android Bundle. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class MatchupEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val matchups = FakeMatchupRepository()
    private val comments = FakeMatchupCommentRepository()
    private val metagames = FakeMetagameRepository(DeckFormat.PAUPER to "Many Elves")
    private lateinit var deletions: PendingDeletionManager

    @Before
    fun setUp() {
        decks.decks.value = mapOf(1L to TestData.deck(1, format = DeckFormat.PAUPER))
        decks.cards.value = mapOf(
            1L to listOf(
                TestData.deckCard(1, "Lightning Bolt", 4, DeckBoard.MAIN),
                TestData.deckCard(2, "Pyroblast", 2, DeckBoard.SIDEBOARD),
            ),
        )
    }

    private fun TestScope.createViewModel(
        matchupId: Long? = null,
        handle: SavedStateHandle = SavedStateHandle(route = MatchupEditorRoute(1, matchupId)),
    ): MatchupEditorViewModel {
        deletions = PendingDeletionManager(backgroundScope)
        val viewModel = MatchupEditorViewModel(
            handle, decks, matchups, SaveMatchupUseCase(decks, matchups), FakeAiMatchupRepository(), PendingAiDraftStore(),
            comments, metagames, deletions,
        )
        // Keeps the WhileSubscribed state flow active, like the screen does.
        viewModel.uiState.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        return viewModel
    }

    private val MatchupEditorViewModel.content: EditorContent
        get() = (uiState.value.content as UiState.Success).data

    private fun MatchupEditorViewModel.row(
        name: String,
        action: SideboardAction,
        order: PlayOrder = PlayOrder.ON_THE_PLAY,
    ) = content.rows(order, action).single { it.name == name }

    @Test
    fun `comments of the matchup are edited and deleted without changing its draft`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, deckId = 1))
        comments.addComment(7, "Pyroblast was dead")
        comments.addComment(7, "Cut a Bolt instead")
        comments.addComment(8, "Another matchup")
        val viewModel = createViewModel(matchupId = 7)
        assertEquals(
            listOf("Pyroblast was dead", "Cut a Bolt instead"),
            viewModel.uiState.value.comments.map { it.text },
        )

        viewModel.onCommentEdit(viewModel.uiState.value.comments.first())
        viewModel.onCommentEditChange("   ")
        viewModel.onCommentEditSave()
        assertEquals("a blank text is not saved", 3, comments.comments.value.size)
        viewModel.onCommentEditChange("Pyroblast was great")
        viewModel.onCommentEditSave()
        viewModel.onCommentDeleteRequest(viewModel.uiState.value.comments.last())
        viewModel.onCommentDeleteConfirm()

        assertEquals(listOf("Pyroblast was great"), viewModel.uiState.value.comments.map { it.text })
        assertEquals(null, viewModel.uiState.value.commentEdit)
        assertFalse(viewModel.content.isDirty)
        assertTrue(matchups.updated.isEmpty())
    }

    @Test
    fun `a new matchup suggests the metagame of its format and takes nothing from it`() = runTest {
        val viewModel = createViewModel()

        assertEquals("Many Elves", viewModel.uiState.value.localMeta)
        assertEquals("", viewModel.content.draft.opponentName)
        assertFalse(viewModel.content.isDirty)

        viewModel.onFormatChange(DeckFormat.MODERN)
        assertEquals(null, viewModel.uiState.value.localMeta)
    }

    @Test
    fun `a saved matchup has no metagame suggestion`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, deckId = 1))

        assertEquals(null, createViewModel(matchupId = 7).uiState.value.localMeta)
    }

    @Test
    fun `new matchup offers sideboard cards for IN and main deck cards for OUT`() = runTest {
        val viewModel = createViewModel()

        assertTrue(viewModel.content.isNew)
        assertEquals(DeckFormat.PAUPER, viewModel.content.draft.format)
        PlayOrder.entries.forEach { order ->
            assertEquals(listOf("Pyroblast" to 2), viewModel.content.rows(order, IN).map { it.name to it.available })
            assertEquals(
                listOf("Lightning Bolt" to 4),
                viewModel.content.rows(order, OUT).map { it.name to it.available },
            )
        }
        assertFalse(viewModel.content.canSave)
    }

    @Test
    fun `the plans and advice on the play and on the draw are edited separately`() = runTest {
        val viewModel = createViewModel()
        viewModel.onOpponentNameChange("Tron")

        viewModel.onIncrement(viewModel.row("Pyroblast", IN))
        viewModel.onNotesChange("Race them")
        viewModel.onOrderSelected(PlayOrder.ON_THE_DRAW)
        repeat(2) { viewModel.onIncrement(viewModel.row("Pyroblast", IN, PlayOrder.ON_THE_DRAW)) }
        viewModel.onNotesChange("Hold the counters")

        assertEquals(1, viewModel.row("Pyroblast", IN).quantity)
        assertEquals(2, viewModel.row("Pyroblast", IN, PlayOrder.ON_THE_DRAW).quantity)
        assertEquals("Race them", viewModel.content.draft.notes)
        assertEquals("Hold the counters", viewModel.content.draft.notesOnTheDraw)
        assertEquals(1, viewModel.content.validation.totalIn(PlayOrder.ON_THE_PLAY))
        assertEquals(2, viewModel.content.validation.totalIn(PlayOrder.ON_THE_DRAW))
    }

    @Test
    fun `quantity cannot exceed the section and imbalance only warns`() = runTest {
        val viewModel = createViewModel()
        viewModel.onOpponentNameChange("Tron")

        repeat(5) { viewModel.onIncrement(viewModel.row("Pyroblast", IN)) }

        assertEquals(2, viewModel.row("Pyroblast", IN).quantity)
        assertFalse(viewModel.row("Pyroblast", IN).canIncrement)
        assertTrue(viewModel.content.validation.isUnbalanced)
        assertTrue(viewModel.content.canSave)

        viewModel.onDecrement(viewModel.row("Pyroblast", IN))
        viewModel.onIncrement(viewModel.row("Lightning Bolt", OUT))
        assertFalse(viewModel.content.validation.isUnbalanced)
    }

    @Test
    fun `a protected card cannot be added to OUT`() = runTest {
        decks.cards.value = mapOf(
            1L to listOf(
                TestData.deckCard(1, "Land Grant", 4, DeckBoard.MAIN).copy(isProtected = true),
                TestData.deckCard(2, "Pyroblast", 2, DeckBoard.SIDEBOARD),
            ),
        )
        val viewModel = createViewModel()

        repeat(2) { viewModel.onIncrement(viewModel.row("Land Grant", OUT)) }

        assertEquals(0, viewModel.row("Land Grant", OUT).quantity)
        assertTrue(viewModel.row("Land Grant", OUT).isProtected)
        assertFalse(viewModel.row("Land Grant", OUT).canIncrement)
    }

    @Test
    fun `a saved plan that takes out a protected card is shown with a warning`() = runTest {
        decks.cards.value = mapOf(
            1L to listOf(
                TestData.deckCard(1, "Land Grant", 4, DeckBoard.MAIN).copy(isProtected = true),
                TestData.deckCard(2, "Pyroblast", 2, DeckBoard.SIDEBOARD),
            ),
        )
        matchups.plans.value = listOf(
            TestData.plan(7, deckId = 1, changes = listOf(TestData.change(1, "Land Grant", OUT, 1))),
        )

        val viewModel = createViewModel(matchupId = 7)

        assertEquals(listOf("Land Grant"), viewModel.content.protectedOut)
    }

    @Test
    fun `save sends the draft and finishes`() = runTest {
        val viewModel = createViewModel()
        viewModel.onOpponentNameChange("Tron")
        viewModel.onNotesChange("Counter the lands")
        viewModel.onFormatChange(DeckFormat.LEGACY)
        viewModel.onIncrement(viewModel.row("Pyroblast", IN))

        viewModel.onSave()

        val content = matchups.created.single()
        assertEquals(1L, content.deckId)
        assertEquals("Tron", content.opponentName)
        assertEquals("Counter the lands", content.notes)
        assertEquals(DeckFormat.LEGACY, content.format)
        assertEquals(listOf(SideboardEntry(2, IN, 1)), content.entries)
        assertTrue(viewModel.uiState.value.isFinished)
    }

    @Test
    fun `existing plan that no longer fits is shown with issues and can be fitted`() = runTest {
        matchups.plans.value = listOf(
            TestData.plan(
                7, opponent = "Elves",
                changes = listOf(
                    TestData.change(2, "Pyroblast", IN, 3),
                    TestData.change(9, "Removed Card", OUT, 2),
                ),
            ),
        )
        val viewModel = createViewModel(matchupId = 7)

        assertFalse(viewModel.content.validation.isValid)
        assertFalse(viewModel.content.canSave)
        val removed = viewModel.row("Removed Card", OUT)
        assertEquals(0, removed.available)
        assertEquals(2, removed.quantity)

        viewModel.onFitToDeck()

        assertTrue(viewModel.content.validation.isValid)
        assertEquals(2, viewModel.row("Pyroblast", IN).quantity)
        assertTrue(viewModel.content.canSave)
        viewModel.onSave()
        assertEquals(listOf(SideboardEntry(2, IN, 2)), matchups.updated.single().second.entries)
    }

    @Test
    fun `deck change while editing re-validates the draft`() = runTest {
        val viewModel = createViewModel()
        viewModel.onOpponentNameChange("Tron")
        repeat(2) { viewModel.onIncrement(viewModel.row("Pyroblast", IN)) }

        decks.cards.value = mapOf(1L to listOf(TestData.deckCard(2, "Pyroblast", 1, DeckBoard.SIDEBOARD)))

        assertFalse(viewModel.content.validation.isValid)
        assertFalse(viewModel.content.canSave)
    }

    @Test
    fun `back asks before dropping unsaved changes`() = runTest {
        val viewModel = createViewModel()
        viewModel.onNotesChange("something")

        viewModel.onBack()
        assertTrue(viewModel.uiState.value.isConfirmingDiscard)
        assertFalse(viewModel.uiState.value.isFinished)

        viewModel.onDiscardConfirm()
        assertTrue(viewModel.uiState.value.isFinished)
    }

    @Test
    fun `back without changes closes at once`() = runTest {
        val viewModel = createViewModel()

        viewModel.onBack()

        assertTrue(viewModel.uiState.value.isFinished)
    }

    @Test
    fun `draft is restored from saved state`() = runTest {
        val handle = SavedStateHandle(route = MatchupEditorRoute(1, null))
        val first = createViewModel(handle = handle)
        first.onOpponentNameChange("Restored")
        first.onIncrement(first.row("Pyroblast", IN))

        // A new ViewModel with the same saved state, as after process death.
        val second = createViewModel(handle = handle)

        assertEquals("Restored", second.content.draft.opponentName)
        assertEquals(1, second.row("Pyroblast", IN).quantity)
        assertTrue(second.content.isDirty)
    }

    @Test
    fun `copy and delete of a saved matchup`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, opponent = "Elves"))
        val viewModel = createViewModel(matchupId = 7)

        viewModel.onCopy("Elves (copy)")
        assertEquals(listOf(7L to "Elves (copy)"), matchups.copied)
        assertEquals(500L, viewModel.uiState.value.copiedMatchupId)

        viewModel.onDeleteRequest()
        viewModel.onDeleteConfirm()
        assertTrue(viewModel.uiState.value.isFinished)
        assertEquals(emptyList<Long>(), matchups.deleted)
        assertEquals(listOf(7L), deletions.deletions.value.map { it.matchupId })

        testScheduler.advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS + 1)
        testScheduler.runCurrent()
        assertEquals(listOf(7L), matchups.deleted)
        assertTrue(deletions.deletions.value.isEmpty())
    }

    @Test
    fun `deleting a matchup can be undone before the window ends`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, opponent = "Elves"))
        val viewModel = createViewModel(matchupId = 7)

        viewModel.onDeleteConfirm()
        assertTrue(viewModel.uiState.value.isFinished)
        val pending = deletions.deletions.value.single()
        assertEquals("Elves", pending.name)
        assertTrue(deletions.undo(pending.id))

        testScheduler.advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS + 1)
        testScheduler.runCurrent()
        assertEquals(emptyList<Long>(), matchups.deleted)
        assertTrue(deletions.deletions.value.isEmpty())
    }

    @Test
    fun `matchup of another deck is not opened`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, deckId = 2))

        val viewModel = createViewModel(matchupId = 7)

        assertEquals(UiState.Error(AppError.NotFound), viewModel.uiState.value.content)
    }
}
