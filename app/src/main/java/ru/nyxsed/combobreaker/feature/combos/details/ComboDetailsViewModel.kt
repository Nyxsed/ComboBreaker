package ru.nyxsed.combobreaker.feature.combos.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.integration.ComboProvider
import ru.nyxsed.combobreaker.core.domain.repository.ComboRepository
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

data class ComboDetails(
    val match: ComboMatch,
    val providerName: String,
)

/** One combo of a deck's cached search. Works offline. */
@HiltViewModel
class ComboDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    comboRepository: ComboRepository,
    provider: ComboProvider,
) : ViewModel() {

    // The two combo details routes (deck page and Combos tab) share these argument names.
    private val deckId: Long = checkNotNull(savedStateHandle["deckId"])
    private val comboId: String = checkNotNull(savedStateHandle["comboId"])

    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<ComboDetails>> =
        retryTrigger.restartable {
            comboRepository.observeMatch(deckId, comboId)
                .map { match ->
                    ComboDetails(match ?: throw AppException(AppError.NotFound), provider.providerName)
                }
                .asUiState()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()
}
