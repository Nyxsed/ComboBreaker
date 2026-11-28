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
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.playmode.navigation.PlayPlanRoute
import javax.inject.Inject

data class PlayPlanContent(
    val deckName: String,
    val plan: PlayPlan,
    /** Which of the two plans is shown. */
    val order: PlayOrder,
    /** Play mode always follows the active deck; if it changes, this plan must be left. */
    val isDeckActive: Boolean,
)

/** Read-only: this ViewModel has no actions that change data; it only picks the plan to show. */
@HiltViewModel
class PlayPlanViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    deckRepository: DeckRepository,
    observePlayPlan: ObservePlayPlanUseCase,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<PlayPlanRoute>()
    private val retryTrigger = RetryTrigger()
    private val order = savedStateHandle.getStateFlow(KEY_ORDER, PlayOrder.ON_THE_PLAY)

    val uiState: StateFlow<UiState<PlayPlanContent>> =
        retryTrigger.restartable {
            combine(
                deckRepository.observeDeck(route.deckId),
                observePlayPlan(route.deckId, route.matchupId),
                order,
            ) { deck, plan, order ->
                if (deck == null || plan == null) throw AppException(AppError.NotFound)
                PlayPlanContent(deckName = deck.name, plan = plan, order = order, isDeckActive = deck.isActive)
            }.asUiState()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()

    fun onOrderSelected(order: PlayOrder) {
        savedStateHandle[KEY_ORDER] = order
    }

    private companion object {
        const val KEY_ORDER = "play_order"
    }
}
