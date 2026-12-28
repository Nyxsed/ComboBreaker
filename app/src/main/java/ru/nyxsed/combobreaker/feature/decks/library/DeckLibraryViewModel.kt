package ru.nyxsed.combobreaker.feature.decks.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.deck.DeckLibraryFilter
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.undo.PendingDeletion
import ru.nyxsed.combobreaker.core.domain.undo.PendingDeletionManager
import ru.nyxsed.combobreaker.core.domain.usecase.FindNewDeckLinkUseCase
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

/** Content of a non-empty library. */
data class DeckLibraryContent(
    /** Decks matching the current search and filter (may be empty). */
    val decks: List<DeckSummary>,
    /** Formats present in the library, offered as filters. */
    val availableFormats: List<DeckFormat>,
)

data class DeckLibraryUiState(
    /** `Empty` means the library has no decks at all. */
    val content: UiState<DeckLibraryContent> = UiState.Loading,
    val query: String = "",
    val formatFilter: DeckFormat? = null,
    val deckPendingDeletion: DeckSummary? = null,
    /** Deletion waiting for undo; the deck is hidden from the list until it ends. */
    val undoDeletion: PendingDeletion? = null,
    val actionError: AppError? = null,
    /** The import screen should be opened. */
    val addDeck: AddDeckRequest? = null,
)

/** @param clipboardLink a new deck's link to import right away, taken from the clipboard. */
data class AddDeckRequest(val clipboardLink: String?)

@HiltViewModel
class DeckLibraryViewModel @Inject constructor(
    private val deckRepository: DeckRepository,
    private val findNewDeckLink: FindNewDeckLinkUseCase,
    private val settings: SettingsDataSource,
    private val pendingDeletions: PendingDeletionManager,
) : ViewModel() {

    private val retryTrigger = RetryTrigger()
    private val query = MutableStateFlow("")
    private val formatFilter = MutableStateFlow<DeckFormat?>(null)
    private var formatFilterChosen = false
    private val pendingDeletion = MutableStateFlow<DeckSummary?>(null)
    private val addDeck = MutableStateFlow<AddDeckRequest?>(null)
    private var addDeckJob: Job? = null

    private val decks = retryTrigger.restartable {
        deckRepository.observeDeckSummaries().asUiState(isEmpty = List<DeckSummary>::isEmpty)
    }

    private data class Extra(
        val error: AppError?,
        val deckDeletion: PendingDeletion?,
        val hiddenDeckIds: Set<Long>,
    )

    private val extra = combine(
        pendingDeletions.lastError,
        pendingDeletions.deletions,
    ) { error, deletions ->
        val deckDeletions = deletions.filter { it.kind == PendingDeletion.Kind.DECK }
        Extra(
            error = error,
            // Only the latest offer can be undone; earlier ones are already being deleted.
            deckDeletion = deckDeletions.firstOrNull { !it.isDeleting },
            hiddenDeckIds = deckDeletions.mapNotNullTo(mutableSetOf()) { it.deckId },
        )
    }

    private val library =
        combine(decks, query, formatFilter, pendingDeletion, extra) { decks, query, format, pending, extra ->
            DeckLibraryUiState(
                content = decks.toContent(query, format, extra.hiddenDeckIds),
                query = query,
                formatFilter = format,
                deckPendingDeletion = pending,
                undoDeletion = extra.deckDeletion,
                actionError = extra.error,
            )
        }

    val uiState: StateFlow<DeckLibraryUiState> =
        combine(library, addDeck) { state, request -> state.copy(addDeck = request) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeckLibraryUiState())

    init {
        // The last opened format survives app restarts; a tap beats a late read.
        viewModelScope.launch {
            settings.libraryFormat.firstOrNull()?.let { stored ->
                if (!formatFilterChosen) formatFilter.value = stored
            }
        }
    }

    /** @param clipboardText what the clipboard holds at the moment of the tap. */
    fun onAddDeck(clipboardText: String?) {
        if (addDeckJob?.isActive == true || addDeck.value != null) return
        addDeckJob = viewModelScope.launch {
            val link = findNewDeckLink(clipboardText)
            addDeck.value = AddDeckRequest(link)
        }
    }

    fun onAddDeckHandled() = addDeck.update { null }

    fun onQueryChange(value: String) = query.update { value }

    fun onFormatFilterChange(format: DeckFormat?) {
        formatFilterChosen = true
        formatFilter.update { format }
        viewModelScope.launch { settings.setLibraryFormat(format) }
    }


    fun onDeleteRequest(deck: DeckSummary) = pendingDeletion.update { deck }

    fun onDeleteDismiss() = pendingDeletion.update { null }

    fun onDeleteConfirm() {
        val deck = pendingDeletion.value ?: return
        pendingDeletion.update { null }
        pendingDeletions.scheduleDeck(deck.deck.id, deck.deck.name) {
            deckRepository.deleteDeck(deck.deck.id)
        }
    }

    fun onDeleteUndo(id: Long) {
        pendingDeletions.undo(id)
    }

    fun onDeleteDismiss(id: Long) {
        pendingDeletions.dismiss(id)
    }

    fun onActionErrorShown() = pendingDeletions.clearError()

    fun onRetry() = retryTrigger.retry()

    private fun UiState<List<DeckSummary>>.toContent(
        query: String,
        format: DeckFormat?,
        hiddenDeckIds: Set<Long>,
    ): UiState<DeckLibraryContent> =
        when (this) {
            is UiState.Success -> {
                val remaining = if (hiddenDeckIds.isEmpty()) data else data.filterNot { it.deck.id in hiddenDeckIds }
                // A format filter for a format no longer present would hide everything; ignore it.
                val available = DeckLibraryFilter.availableFormats(remaining)
                val effectiveFormat = format?.takeIf { it in available }
                UiState.Success(DeckLibraryContent(DeckLibraryFilter.apply(remaining, query, effectiveFormat), available))
            }
            UiState.Loading -> UiState.Loading
            UiState.Empty -> UiState.Empty
            is UiState.Error -> this
        }
}
