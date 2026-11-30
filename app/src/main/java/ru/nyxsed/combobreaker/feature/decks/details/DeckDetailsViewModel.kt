package ru.nyxsed.combobreaker.feature.decks.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.deck.CardGroup
import ru.nyxsed.combobreaker.core.domain.deck.groupByType
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.map
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupOverview
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupSearch
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFaceCard
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.decks.navigation.DeckDetailsRoute
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import javax.inject.Inject

data class DeckDetails(
    val deck: Deck,
    /** Non-empty sections in [DeckBoard] order. */
    val boards: List<BoardSection>,
    /** All matchups of this deck. */
    val matchups: List<MatchupOverview>,
    /** Pictures representing the deck. */
    val faceCards: List<DeckFaceCard> = emptyList(),
    /** Matchups of the AI assistant: `true` if the deck changed since the recommendation. */
    val aiMatchups: Map<Long, Boolean> = emptyMap(),
)

/** Tabs of the deck page. */
enum class DeckDetailsTab { CARDS, MATCHUPS, COMBOS, COACH, FINDER }

data class BoardSection(
    val board: DeckBoard,
    val cards: List<DeckCard>,
) {
    val totalQuantity: Int = cards.sumOf { it.quantity }

    /** The cards of this section ordered by type, then name. Sections are never mixed. */
    val groups: List<CardGroup> = cards.groupByType()
}

/** Notes editor dialog state; `null` when the dialog is closed. */
data class NotesDraft(val text: String)

data class DeckDetailsUiState(
    val content: UiState<DeckDetails> = UiState.Loading,
    val tab: DeckDetailsTab = DeckDetailsTab.CARDS,
    val matchupQuery: String = "",
    /** Matchups of the deck matching [matchupQuery]. */
    val visibleMatchups: List<MatchupOverview> = emptyList(),
    val matchupPendingDeletion: MatchupOverview? = null,
    val notesDraft: NotesDraft? = null,
    val isConfirmingDelete: Boolean = false,
    /** The deck was deleted from this screen; the screen should close. */
    val isDeleted: Boolean = false,
    val actionError: AppError? = null,
)

@HiltViewModel
class DeckDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val matchupRepository: MatchupRepository,
    observeMatchupOverviews: ObserveMatchupOverviewsUseCase,
    aiMatchupRepository: AiMatchupRepository,
) : ViewModel() {

    val deckId: Long = savedStateHandle.toRoute<DeckDetailsRoute>().deckId

    private val retryTrigger = RetryTrigger()
    private val notesDraft = MutableStateFlow<NotesDraft?>(null)
    private val isConfirmingDelete = MutableStateFlow(false)
    private val isDeleted = MutableStateFlow(false)
    private val actionError = MutableStateFlow<AppError?>(null)

    private val content = retryTrigger.restartable {
        val deckContent = combine(
            deckRepository.observeDeck(deckId),
            deckRepository.observeDeckCards(deckId),
            observeMatchupOverviews(deckId),
            deckRepository.observeDeckSummaries(),
        ) { deck, cards, matchups, summaries ->
            if (deck == null) throw AppException(AppError.NotFound)
            DeckDetails(
                deck = deck,
                boards = cards.toBoardSections(),
                matchups = matchups,
                faceCards = summaries.firstOrNull { it.deck.id == deckId }?.faceCards.orEmpty(),
            )
        }
        // Without the AI information only its marks are missing.
        combine(deckContent, aiMatchupRepository.observeDeckInfo(deckId).catch { emit(emptyMap()) }) { details, ai ->
            val cards = details.boards.flatMap { it.cards }
            val fingerprint = DeckSnapshotFactory.fingerprint(details.deck.format, cards)
            details.copy(aiMatchups = ai.mapValues { it.value.generation.deckFingerprint != fingerprint })
        }.asUiState()
    }

    private val matchupsControls = MutableStateFlow(MatchupsControls())

    private val dialogs =
        combine(notesDraft, isConfirmingDelete, isDeleted, actionError) { draft, confirming, deleted, error ->
            DeckDetailsUiState(
                notesDraft = draft,
                isConfirmingDelete = confirming,
                isDeleted = deleted,
                actionError = error,
            )
        }

    val uiState: StateFlow<DeckDetailsUiState> =
        combine(content, matchupsControls, dialogs) { content, controls, state ->
            val matchups = (content as? UiState.Success)?.data?.matchups.orEmpty()
            state.copy(
                content = content,
                tab = controls.tab,
                matchupQuery = controls.query,
                visibleMatchups = MatchupSearch.apply(matchups, controls.query),
                matchupPendingDeletion = controls.pendingDeletion,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeckDetailsUiState())

    fun onTabSelected(tab: DeckDetailsTab) = matchupsControls.update { it.copy(tab = tab) }

    fun onMatchupQueryChange(query: String) = matchupsControls.update { it.copy(query = query) }

    fun onCopyMatchup(matchup: MatchupOverview, newName: String) {
        // The search is cleared so that the new copy is visible.
        matchupsControls.update { it.copy(query = "") }
        launchAction { matchupRepository.copyMatchup(matchup.id, newName).map { } }
    }

    fun onDeleteMatchupRequest(matchup: MatchupOverview) =
        matchupsControls.update { it.copy(pendingDeletion = matchup) }

    fun onDeleteMatchupDismiss() = matchupsControls.update { it.copy(pendingDeletion = null) }

    fun onDeleteMatchupConfirm() {
        val matchup = matchupsControls.value.pendingDeletion ?: return
        onDeleteMatchupDismiss()
        launchAction { matchupRepository.deleteMatchup(matchup.id) }
    }

    fun onRetry() = retryTrigger.retry()

    fun onSetActive() = launchAction { deckRepository.setActiveDeck(deckId) }

    fun onEditNotes() {
        val current = (uiState.value.content as? UiState.Success)?.data?.deck?.notes.orEmpty()
        notesDraft.update { NotesDraft(current) }
    }

    fun onNotesDraftChange(text: String) = notesDraft.update { it?.copy(text = text) }

    fun onNotesDismiss() = notesDraft.update { null }

    fun onNotesSave() {
        val draft = notesDraft.value ?: return
        notesDraft.update { null }
        launchAction { deckRepository.updateNotes(deckId, draft.text) }
    }

    fun onDeleteRequest() = isConfirmingDelete.update { true }

    fun onDeleteDismiss() = isConfirmingDelete.update { false }

    fun onDeleteConfirm() {
        isConfirmingDelete.update { false }
        viewModelScope.launch {
            when (val result = deckRepository.deleteDeck(deckId)) {
                is AppResult.Success -> isDeleted.update { true }
                is AppResult.Failure -> actionError.update { result.error }
            }
        }
    }

    fun onActionErrorShown() = actionError.update { null }

    private fun launchAction(action: suspend () -> AppResult<Unit>) {
        viewModelScope.launch {
            val result = action()
            if (result is AppResult.Failure) actionError.update { result.error }
        }
    }
}

private data class MatchupsControls(
    val tab: DeckDetailsTab = DeckDetailsTab.CARDS,
    val query: String = "",
    val pendingDeletion: MatchupOverview? = null,
)

internal fun List<DeckCard>.toBoardSections(): List<BoardSection> {
    val byBoard = groupBy { it.board }
    return DeckBoard.entries.mapNotNull { board ->
        byBoard[board]?.let { BoardSection(board, it) }
    }
}
