package ru.nyxsed.combobreaker.feature.decks.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.deck.DeckLibraryFilter
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.onFailure
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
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
)

@HiltViewModel
class DeckLibraryViewModel @Inject constructor(
    private val deckRepository: DeckRepository,
) : ViewModel() {

    private val retryTrigger = RetryTrigger()
    private val query = MutableStateFlow("")
    private val formatFilter = MutableStateFlow<DeckFormat?>(null)
    private val pendingDeletion = MutableStateFlow<DeckSummary?>(null)
    private val actionError = MutableStateFlow<AppError?>(null)

    private val decks = retryTrigger.restartable {
        deckRepository.observeDeckSummaries().asUiState(isEmpty = List<DeckSummary>::isEmpty)
    }

    val uiState: StateFlow<DeckLibraryUiState> =
        combine(decks, query, formatFilter, pendingDeletion, actionError) { decks, query, format, pending, error ->
            DeckLibraryUiState(
                content = decks.toContent(query, format),
                query = query,
                formatFilter = format,
                deckPendingDeletion = pending,
                actionError = error,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeckLibraryUiState())

    fun onQueryChange(value: String) = query.update { value }

    fun onFormatFilterChange(format: DeckFormat?) = formatFilter.update { format }

    fun onSetActive(deckId: Long) = launchAction { deckRepository.setActiveDeck(deckId) }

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
