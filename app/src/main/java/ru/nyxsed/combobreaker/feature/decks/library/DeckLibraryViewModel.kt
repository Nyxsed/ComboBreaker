package ru.nyxsed.combobreaker.feature.decks.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

@HiltViewModel
class DeckLibraryViewModel @Inject constructor(
    deckRepository: DeckRepository,
) : ViewModel() {

    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<List<DeckSummary>>> =
        retryTrigger.restartable {
            deckRepository.observeDeckSummaries().asUiState(isEmpty = List<DeckSummary>::isEmpty)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()
}
