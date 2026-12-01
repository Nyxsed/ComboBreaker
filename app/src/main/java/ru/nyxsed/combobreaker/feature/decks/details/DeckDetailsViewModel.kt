package ru.nyxsed.combobreaker.feature.decks.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
import ru.nyxsed.combobreaker.core.domain.deck.DeckDiff
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.usecase.CardRefreshOutcome
import ru.nyxsed.combobreaker.core.domain.usecase.CardRefreshProgress
import ru.nyxsed.combobreaker.core.domain.usecase.CardRefreshScope
import ru.nyxsed.combobreaker.core.domain.usecase.DeckImportRequest
import ru.nyxsed.combobreaker.core.domain.usecase.ImportDeckUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.PreparedImport
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshDeckCardDataUseCase
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.feature.decks.validation.DeckValidation
import ru.nyxsed.combobreaker.feature.decks.validation.DeckValidator
import ru.nyxsed.combobreaker.core.domain.deck.groupByType
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.map
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupOverview
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupSearch
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardUsage
import ru.nyxsed.combobreaker.core.domain.matchup.sideboardUsage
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
) {
    /** Where the sideboard cards are brought in, by card id; a card of no matchup is missing. */
    val sideboardUsage: Map<Long, SideboardUsage> = matchups.map { it.plan }.sideboardUsage()
}

/** What the deck page is waiting for. Only one thing at a time. */
sealed interface DeckBusy {
    /** Loading the data of the cards from Scryfall; [progress] counts requests. */
    data class RefreshingCards(val progress: CardRefreshProgress) : DeckBusy

    /** Reading the deck from its source, to compare it with the saved one. */
    data object Comparing : DeckBusy

    /** Saving the new version of the deck. */
    data object Applying : DeckBusy
}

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
    val busy: DeckBusy? = null,
    /** The result of the last update of card data; shown once. */
    val refreshOutcome: CardRefreshOutcome? = null,
    /** How the saved deck differs from its source; shown in a dialog. */
    val comparison: DeckDiff? = null,
    /** What the deck breaks in its format after an update from the source; shown once, only if it breaks something. */
    val updateIssues: DeckValidation? = null,
)

private data class Pending(
    val busy: DeckBusy?,
    val outcome: CardRefreshOutcome?,
    val comparison: DeckDiff?,
    val updateIssues: DeckValidation?,
)

@HiltViewModel
class DeckDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val matchupRepository: MatchupRepository,
    observeMatchupOverviews: ObserveMatchupOverviewsUseCase,
    aiMatchupRepository: AiMatchupRepository,
    private val jobs: AiJobs,
    private val importDeck: ImportDeckUseCase,
    private val refreshCardData: RefreshDeckCardDataUseCase,
) : ViewModel() {

    val deckId: Long = savedStateHandle.toRoute<DeckDetailsRoute>().deckId

    private val retryTrigger = RetryTrigger()
    private val notesDraft = MutableStateFlow<NotesDraft?>(null)
    private val isConfirmingDelete = MutableStateFlow(false)
    private val isDeleted = MutableStateFlow(false)
    private val actionError = MutableStateFlow<AppError?>(null)
    private val busy = MutableStateFlow<DeckBusy?>(null)
    private val refreshOutcome = MutableStateFlow<CardRefreshOutcome?>(null)
    private val comparison = MutableStateFlow<DeckDiff?>(null)
    private val updateIssues = MutableStateFlow<DeckValidation?>(null)
    private var busyJob: Job? = null

    /** The new version of the deck, read from its source and waiting for the user's decision. */
    private var prepared: PreparedImport? = null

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

    private val pending = combine(busy, refreshOutcome, comparison, updateIssues) { busy, outcome, comparison, issues ->
        Pending(busy, outcome, comparison, issues)
    }

    val uiState: StateFlow<DeckDetailsUiState> =
        combine(content, matchupsControls, dialogs, jobs.jobs, pending) { content, controls, state, jobs, pending ->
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
                busy = pending.busy,
                refreshOutcome = pending.outcome,
                comparison = pending.comparison,
                updateIssues = pending.updateIssues,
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

    /** Asks Scryfall about every card of the deck: its data, its legality and its rulings. */
    fun onRefreshCardData() {
        runBusy(DeckBusy.RefreshingCards(CardRefreshProgress(0, 0))) {
            val result = refreshCardData(deckId, CardRefreshScope.EVERYTHING) { progress ->
                busy.value = DeckBusy.RefreshingCards(progress)
            }
            when (result) {
                is AppResult.Success -> refreshOutcome.value = result.data
                is AppResult.Failure -> actionError.value = result.error
            }
        }
    }

    fun onRefreshOutcomeShown() = refreshOutcome.update { null }

    fun onBusyCancel() {
        busyJob?.cancel()
    }

    /** Reads the deck from its source and shows how the saved deck differs; nothing is changed. */
    fun onCompareWithSource() {
        val source = (uiState.value.content as? UiState.Success)?.data?.deck?.source ?: return
        val link = source.externalUrl?.takeIf { source.type == DeckSourceType.MOXFIELD } ?: return
        runBusy(DeckBusy.Comparing) {
            when (val result = importDeck.prepare(DeckImportRequest(ImportInputKind.LINK, link, targetDeckId = deckId))) {
                is AppResult.Failure -> actionError.value = result.error
                is AppResult.Success -> {
                    prepared = result.data
                    comparison.value = result.data.diff ?: DeckDiff()
                }
            }
        }
    }

    fun onComparisonApply() {
        val ready = prepared ?: return
        prepared = null
        comparison.value = null
        runBusy(DeckBusy.Applying) {
            when (val result = importDeck.apply(ready)) {
                is AppResult.Failure -> actionError.value = result.error
                // What the update brought is described by Scryfall later; the deck is saved either way.
                is AppResult.Success -> {
                    refreshCardData(deckId, CardRefreshScope.MISSING_DATA)
                    updateIssues.value = errorsOfSavedDeck()
                }
            }
        }
    }

    fun onUpdateIssuesDismiss() = updateIssues.update { null }

    /** The rule breaks of the deck as saved now; `null` when there are none or the deck cannot be read. */
    private suspend fun errorsOfSavedDeck(): DeckValidation? =
        try {
            val deck = deckRepository.observeDeck(deckId).first() ?: return null
            val errors = DeckValidator.validate(deck.format, deckRepository.observeDeckCards(deckId).first()).errors
            errors.takeIf { it.isNotEmpty() }?.let(::DeckValidation)
        } catch (e: AppException) {
            null
        }

    fun onComparisonDismiss() {
        prepared = null
        comparison.value = null
    }

    private fun runBusy(state: DeckBusy, block: suspend () -> Unit) {
        if (busy.value != null) return
        busy.value = state
        busyJob = viewModelScope.launch {
            try {
                block()
            } finally {
                busy.value = null
            }
        }
    }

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
