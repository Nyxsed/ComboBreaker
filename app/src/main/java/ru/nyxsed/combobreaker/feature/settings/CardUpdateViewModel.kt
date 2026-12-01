package ru.nyxsed.combobreaker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.usecase.CardRefreshOutcome
import ru.nyxsed.combobreaker.core.domain.usecase.CardRefreshProgress
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshCardDataUseCase
import javax.inject.Inject

data class CardUpdateUiState(
    val isRunning: Boolean = false,
    val progress: CardRefreshProgress? = null,
    /** The result of the last update; kept until the next one starts. */
    val outcome: CardRefreshOutcome? = null,
    val error: AppError? = null,
)

/** The update of the Scryfall data of every card the library's decks use. */
@HiltViewModel
class CardUpdateViewModel @Inject constructor(
    private val refreshCardData: RefreshCardDataUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CardUpdateUiState())
    val uiState: StateFlow<CardUpdateUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    fun onUpdate() {
        if (_uiState.value.isRunning) return
        _uiState.value = CardUpdateUiState(isRunning = true)
        job = viewModelScope.launch {
            try {
                when (val result = refreshCardData.refreshLibrary { progress -> _uiState.update { it.copy(progress = progress) } }) {
                    is AppResult.Success -> _uiState.value = CardUpdateUiState(outcome = result.data)
                    is AppResult.Failure -> _uiState.value = CardUpdateUiState(error = result.error)
                }
            } finally {
                // A cancelled update keeps what was saved; nothing is shown for it.
                if (_uiState.value.isRunning) _uiState.value = CardUpdateUiState()
            }
        }
    }

    fun onCancel() {
        job?.cancel()
    }
}
