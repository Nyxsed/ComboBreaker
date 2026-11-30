package ru.nyxsed.combobreaker.feature.playmode.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupOverview
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

/** The deck being played and its matchups, to pick the opponent from. */
data class PlayHome(
    val deck: Deck,
    val matchups: List<MatchupOverview>,
)

@HiltViewModel
class PlayModeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    deckRepository: DeckRepository,
    observeMatchupOverviews: ObserveMatchupOverviewsUseCase,
) : ViewModel() {

    /** `PlayModeRoute.deckId`. */
    private val deckId: Long = checkNotNull(savedStateHandle["deckId"])
    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<PlayHome>> =
        retryTrigger.restartable {
            combine(deckRepository.observeDeck(deckId), observeMatchupOverviews(deckId)) { deck, matchups ->
                PlayHome(deck ?: throw AppException(AppError.NotFound), matchups)
            }.asUiState()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()
}
