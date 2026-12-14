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
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.onFailure
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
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
) : ViewModel() {

    private val retryTrigger = RetryTrigger()
    private val query = MutableStateFlow("")
    private val formatFilter = MutableStateFlow<DeckFormat?>(null)
    private var formatFilterChosen = false
    private val pendingDeletion = MutableStateFlow<DeckSummary?>(null)
    private val actionError = MutableStateFlow<AppError?>(null)
    private val addDeck = MutableStateFlow<AddDeckRequest?>(null)
    private var addDeckJob: Job? = null

    private val decks = retryTrigger.restartable {
        deckRepository.observeDeckSummaries().asUiState(isEmpty = List<DeckSummary>::isEmpty)
    }

    private val library =
        combine(decks, query, formatFilter, pendingDeletion, actionError) { decks, query, format, pending, error ->
            DeckLibraryUiState(
                content = decks.toContent(query, format),
                query = query,
                formatFilter = format,
                deckPendingDeletion = pending,
                actionError = error,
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
        launchAction { deckRepository.deleteDeck(deck.deck.id) }
    }

    fun onActionErrorShown() = actionError.update { null }

    fun onRetry() = retryTrigger.retry()

    private fun launchAction(action: suspend () -> AppResult<Unit>) {
        viewModelScope.launch { action().onFailure { error -> actionError.update { error } } }
    }

    private fun UiState<List<DeckSummary>>.toContent(query: String, format: DeckFormat?): UiState<DeckLibraryContent> =
        when (this) {
            is UiState.Success -> {
                // A format filter for a format no longer present would hide everything; ignore it.
                val available = DeckLibraryFilter.availableFormats(data)
                val effectiveFormat = format?.takeIf { it in available }
                UiState.Success(DeckLibraryContent(DeckLibraryFilter.apply(data, query, effectiveFormat), available))
            }
            UiState.Loading -> UiState.Loading
            UiState.Empty -> UiState.Empty
            is UiState.Error -> this
        }
}
