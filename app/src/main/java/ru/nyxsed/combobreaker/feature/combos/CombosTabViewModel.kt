package ru.nyxsed.combobreaker.feature.combos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.onFailure
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckSummary
import javax.inject.Inject

data class CombosTabUiState(
    /** Saved decks, to show the active one and to choose another. */
    val decks: List<DeckSummary> = emptyList(),
    val isSwitchingDeck: Boolean = false,
    val actionError: AppError? = null,
) {
    val activeDeck: DeckSummary? get() = decks.firstOrNull { it.deck.isActive }
}

/** The active deck block of the "Combos" tab; the combos themselves are [list.CombosViewModel]'s. */
@HiltViewModel
class CombosTabViewModel @Inject constructor(
    private val deckRepository: DeckRepository,
) : ViewModel() {

    private val isSwitchingDeck = MutableStateFlow(false)
    private val actionError = MutableStateFlow<AppError?>(null)

    val uiState: StateFlow<CombosTabUiState> =
        combine(
            // A read failure is reported by the combo list, which reads the same data.
            deckRepository.observeDeckSummaries().catch { emit(emptyList()) },
            isSwitchingDeck,
            actionError,
            ::CombosTabUiState,
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CombosTabUiState())

    fun onDeckSelected(deckId: Long) {
        isSwitchingDeck.update { false }
        viewModelScope.launch {
            deckRepository.setActiveDeck(deckId).onFailure { error -> actionError.update { error } }
        }
    }

    fun onSwitchDeckRequest() = isSwitchingDeck.update { true }

    fun onSwitchDeckDismiss() = isSwitchingDeck.update { false }

    fun onActionErrorShown() = actionError.update { null }
}
