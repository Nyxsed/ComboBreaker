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
import ru.nyxsed.combobreaker.feature.matchups.list.AiMatchupMark
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJob
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ArchetypeNames
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.isEmpty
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
    /** The marks of the matchups of the AI assistant, by matchup id. */
    val aiMatchups: Map<Long, AiMatchupMark> = emptyMap(),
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
    /** Plans and discoveries of this deck being asked about, and those that failed. */
    val aiJobs: List<AiJob> = emptyList(),
)

@HiltViewModel
class DeckDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val matchupRepository: MatchupRepository,
    observeMatchupOverviews: ObserveMatchupOverviewsUseCase,
    aiMatchupRepository: AiMatchupRepository,
    private val jobs: AiJobs,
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
            details.copy(aiMatchups = aiMarks(details.matchups, ai, fingerprint))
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
        combine(content, matchupsControls, dialogs, jobs.jobs) { content, controls, state, jobs ->
            val matchups = (content as? UiState.Success)?.data?.matchups.orEmpty()
            state.copy(
                content = content,
                tab = controls.tab,
                matchupQuery = controls.query,
                visibleMatchups = MatchupSearch.apply(matchups, controls.query),
                matchupPendingDeletion = controls.pendingDeletion,
                // A finished one is left only until its screen has taken the result.
                aiJobs = jobs.filter {
                    it.deckId == deckId && it.kind != AiJobKind.COACH && it.state !is AiJobState.Done
                },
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

    fun onAiJobCancel(id: Long) = jobs.cancel(listOf(id))

    fun onAiJobHide(id: Long) = jobs.remove(id)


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

private fun aiMarks(
    matchups: List<MatchupOverview>,
    info: Map<Long, MatchupAiInfo>,
    fingerprint: String,
): Map<Long, AiMatchupMark> {
    val opponents = matchups.groupingBy { ArchetypeNames.key(it.plan.matchup.opponentName) }.eachCount()
    return matchups.mapNotNull { overview ->
        val own = info[overview.id] ?: return@mapNotNull null
        val pending = own.pending
        val mark = when {
            // A matchup that was filled by hand since is an ordinary one.
            pending != null -> if (overview.plan.isEmpty) AiMatchupMark.Empty(pending) else return@mapNotNull null
            else -> AiMatchupMark.Generated(
                isOutdated = own.generation.deckFingerprint != fingerprint,
                // The mark has done its work once no other matchup of the opponent is left.
                isCopy = own.isCopy &&
                    opponents.getValue(ArchetypeNames.key(overview.plan.matchup.opponentName)) > 1,
            )
        }
        overview.id to mark
    }.toMap()
}

internal fun List<DeckCard>.toBoardSections(): List<BoardSection> {
    val byBoard = groupBy { it.board }
    return DeckBoard.entries.mapNotNull { board ->
        byBoard[board]?.let { BoardSection(board, it) }
    }
}
