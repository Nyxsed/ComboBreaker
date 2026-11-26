package ru.nyxsed.combobreaker.feature.decks.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.Matchup
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.decks.navigation.DeckDetailsRoute
import javax.inject.Inject

data class DeckDetails(
    val deck: Deck,
    /** Non-empty sections in [DeckBoard] order. */
    val boards: List<BoardSection>,
    val matchups: List<Matchup>,
)

data class BoardSection(
    val board: DeckBoard,
    val cards: List<DeckCard>,
) {
    val totalQuantity: Int = cards.sumOf { it.quantity }
}

/** Notes editor dialog state; `null` when the dialog is closed. */
data class NotesDraft(val text: String)

data class DeckDetailsUiState(
    val content: UiState<DeckDetails> = UiState.Loading,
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
    matchupRepository: MatchupRepository,
) : ViewModel() {

    val deckId: Long = savedStateHandle.toRoute<DeckDetailsRoute>().deckId

    private val retryTrigger = RetryTrigger()
    private val notesDraft = MutableStateFlow<NotesDraft?>(null)
    private val isConfirmingDelete = MutableStateFlow(false)
    private val isDeleted = MutableStateFlow(false)
    private val actionError = MutableStateFlow<AppError?>(null)

    private val content = retryTrigger.restartable {
        combine(
            deckRepository.observeDeck(deckId),
            deckRepository.observeDeckCards(deckId),
            matchupRepository.observeMatchups(deckId),
        ) { deck, cards, matchups ->
            if (deck == null) throw AppException(AppError.NotFound)
            DeckDetails(deck = deck, boards = cards.toBoardSections(), matchups = matchups)
        }.asUiState()
    }

    val uiState: StateFlow<DeckDetailsUiState> =
        combine(content, notesDraft, isConfirmingDelete, isDeleted, actionError, ::DeckDetailsUiState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeckDetailsUiState())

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

internal fun List<DeckCard>.toBoardSections(): List<BoardSection> {
    val byBoard = groupBy { it.board }
    return DeckBoard.entries.mapNotNull { board ->
        byBoard[board]?.let { BoardSection(board, it) }
    }
}
