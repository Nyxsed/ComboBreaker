package ru.nyxsed.combobreaker.feature.playmode.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.onFailure
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupOverview
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

/** What the entry screen of play mode asks the user to do. */
sealed interface PlayHome {
    val decks: List<DeckSummary>

    /** No active deck yet: pick one. */
    data class ChooseDeck(override val decks: List<DeckSummary>) : PlayHome

    /** Pick the opponent among the matchups of the active deck. */
    data class ChooseMatchup(
        val activeDeck: Deck,
        val matchups: List<MatchupOverview>,
        override val decks: List<DeckSummary>,
    ) : PlayHome
}

data class PlayModeUiState(
    /** `Empty` means there are no decks at all. */
    val content: UiState<PlayHome> = UiState.Loading,
    val isSwitchingDeck: Boolean = false,
    val actionError: AppError? = null,
)

@HiltViewModel
class PlayModeViewModel @Inject constructor(
    private val deckRepository: DeckRepository,
    private val observeMatchupOverviews: ObserveMatchupOverviewsUseCase,
) : ViewModel() {

    private val retryTrigger = RetryTrigger()
    private val isSwitchingDeck = MutableStateFlow(false)
    private val actionError = MutableStateFlow<AppError?>(null)

    private val content = retryTrigger.restartable {
        observeHome().asUiState().map { state ->
            // `null` data means the library is empty.
            when (state) {
                is UiState.Success -> state.data?.let { UiState.Success(it) } ?: UiState.Empty
                is UiState.Error -> state
                UiState.Loading -> UiState.Loading
                UiState.Empty -> UiState.Empty
            }
        }
    }

    val uiState: StateFlow<PlayModeUiState> =
        combine(content, isSwitchingDeck, actionError, ::PlayModeUiState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayModeUiState())

    fun onDeckSelected(deckId: Long) {
        isSwitchingDeck.update { false }
        viewModelScope.launch {
            deckRepository.setActiveDeck(deckId).onFailure { error -> actionError.update { error } }
        }
    }

    fun onSwitchDeckRequest() = isSwitchingDeck.update { true }

    fun onSwitchDeckDismiss() = isSwitchingDeck.update { false }

    fun onActionErrorShown() = actionError.update { null }

    fun onRetry() = retryTrigger.retry()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeHome(): Flow<PlayHome?> =
        combine(
            deckRepository.observeActiveDeck(),
            deckRepository.observeDeckSummaries(),
        ) { active, decks -> active to decks }
            .distinctUntilChanged()
            .flatMapLatest { (active, decks) ->
                when {
                    decks.isEmpty() -> flowOf(null)
                    active == null -> flowOf(PlayHome.ChooseDeck(decks))
                    else -> observeMatchupOverviews(active.id).map { PlayHome.ChooseMatchup(active, it, decks) }
                }
            }
}
