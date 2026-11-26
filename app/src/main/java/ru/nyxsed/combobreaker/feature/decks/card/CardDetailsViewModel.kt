package ru.nyxsed.combobreaker.feature.decks.card

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.decks.navigation.CardDetailsRoute
import javax.inject.Inject

/** A card and all its entries (sections) inside one deck. */
data class CardDetails(
    val card: Card,
    /** Entries in [ru.nyxsed.combobreaker.core.model.DeckBoard] order. */
    val entries: List<DeckCard>,
)

@HiltViewModel
class CardDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    deckRepository: DeckRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<CardDetailsRoute>()
    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<CardDetails>> =
        retryTrigger.restartable {
            deckRepository.observeDeckCards(route.deckId)
                .map { cards ->
                    val entries = cards.filter { it.card.id == route.cardId }.sortedBy { it.board.ordinal }
                    if (entries.isEmpty()) throw AppException(AppError.NotFound)
                    CardDetails(card = entries.first().card, entries = entries)
                }
                .asUiState()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()
}
