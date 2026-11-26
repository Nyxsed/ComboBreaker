package ru.nyxsed.combobreaker.feature.decks.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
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
    /** Non-empty boards in [DeckBoard] order. */
    val boards: List<BoardSection>,
    val matchups: List<Matchup>,
)

data class BoardSection(
    val board: DeckBoard,
    val cards: List<DeckCard>,
) {
    val totalQuantity: Int = cards.sumOf { it.quantity }
}

@HiltViewModel
class DeckDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    deckRepository: DeckRepository,
    matchupRepository: MatchupRepository,
) : ViewModel() {

    val deckId: Long = savedStateHandle.toRoute<DeckDetailsRoute>().deckId

    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<DeckDetails>> =
        retryTrigger.restartable {
            combine(
                deckRepository.observeDeck(deckId),
                deckRepository.observeDeckCards(deckId),
                matchupRepository.observeMatchups(deckId),
            ) { deck, cards, matchups ->
                if (deck == null) throw AppException(AppError.NotFound)
                DeckDetails(deck = deck, boards = cards.toBoardSections(), matchups = matchups)
            }.asUiState()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()
}

internal fun List<DeckCard>.toBoardSections(): List<BoardSection> {
    val byBoard = groupBy { it.board }
    return DeckBoard.entries.mapNotNull { board ->
        byBoard[board]?.let { BoardSection(board, it) }
    }
}
