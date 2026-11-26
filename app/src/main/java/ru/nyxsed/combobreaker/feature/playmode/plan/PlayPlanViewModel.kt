package ru.nyxsed.combobreaker.feature.playmode.plan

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
import ru.nyxsed.combobreaker.core.domain.play.PlayPlan
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.usecase.ObservePlayPlanUseCase
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.playmode.navigation.PlayPlanRoute
import javax.inject.Inject

data class PlayPlanContent(
    val deckName: String,
    val plan: PlayPlan,
    /** Play mode always follows the active deck; if it changes, this plan must be left. */
    val isDeckActive: Boolean,
)

/** Read-only: this ViewModel has no actions that change data. */
@HiltViewModel
class PlayPlanViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    deckRepository: DeckRepository,
    observePlayPlan: ObservePlayPlanUseCase,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<PlayPlanRoute>()
    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<PlayPlanContent>> =
        retryTrigger.restartable {
            combine(
                deckRepository.observeDeck(route.deckId),
                observePlayPlan(route.deckId, route.matchupId),
            ) { deck, plan ->
                if (deck == null || plan == null) throw AppException(AppError.NotFound)
                PlayPlanContent(deckName = deck.name, plan = plan, isDeckActive = deck.isActive)
            }.asUiState()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()
}
