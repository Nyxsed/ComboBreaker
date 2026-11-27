package ru.nyxsed.combobreaker.feature.combos.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.combo.ComboFilter
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.integration.ComboProvider
import ru.nyxsed.combobreaker.core.domain.repository.ComboRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

/** A card of the combo and the deck's entry of it, if the deck lists the card. */
data class ComboCardEntry(
    val card: ComboCard,
    val deckCard: DeckCard? = null,
)

data class ComboDetails(
    val match: ComboMatch,
    val providerName: String,
    val deckId: Long = 0,
    /** The cards of the combo in the database's order. */
    val cards: List<ComboCardEntry> = match.combo.cards.map { ComboCardEntry(it) },
)

/** One combo of a deck's cached search. Works offline. */
@HiltViewModel
class ComboDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    comboRepository: ComboRepository,
    deckRepository: DeckRepository,
    provider: ComboProvider,
) : ViewModel() {

    // The two combo details routes (deck page and Combos tab) share these argument names.
    private val deckId: Long = checkNotNull(savedStateHandle["deckId"])
    private val comboId: String = checkNotNull(savedStateHandle["comboId"])

    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<ComboDetails>> =
        retryTrigger.restartable {
            combine(
                comboRepository.observeMatch(deckId, comboId),
                deckRepository.observeDeckCards(deckId),
            ) { match, deckCards ->
                if (match == null) throw AppException(AppError.NotFound)
                ComboDetails(
                    match = match,
                    providerName = provider.providerName,
                    deckId = deckId,
                    cards = match.combo.cards.map { ComboCardEntry(it, ComboFilter.findInDeck(it, deckCards)) },
                )
            }.asUiState()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()
}
