package ru.nyxsed.combobreaker.feature.cardfinder

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.cardfinder.CardMatch
import ru.nyxsed.combobreaker.core.domain.cardfinder.DeckCardFinder
import ru.nyxsed.combobreaker.core.domain.cardfinder.DeckMatches
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.onFailure
import ru.nyxsed.combobreaker.core.domain.integration.CardImageSource
import ru.nyxsed.combobreaker.core.domain.repository.CardFinderSettingsRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.usecase.CardFinderResult
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardsInOtherDecksUseCase
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

/** One result row with the picture candidates of the card. */
data class CardFinderItem(
    val match: CardMatch,
    val imageUrls: List<String>,
)

/** How the matches are shown. */
enum class CardFinderViewMode {
    /** A block per card with the other decks that list it. */
    BY_CARD,

    /** Each other deck with all the found cards it lists. */
    BY_DECK,
}

data class CardFinderContent(
    val result: CardFinderResult,
    /** Matches of [result]; empty unless it is [CardFinderResult.ForDeck]. */
    val items: List<CardFinderItem>,
    /** Saved decks to choose the active one from. */
    val decks: List<DeckSummary>,
) {
    /** [items] grouped by the other decks. */
    val deckGroups: List<DeckMatches> get() = DeckCardFinder.groupByDeck(items.map { it.match })
}

data class CardFinderUiState(
    /** `Empty`: there are no decks at all. */
    val content: UiState<CardFinderContent> = UiState.Loading,
    val isSwitchingDeck: Boolean = false,
    val actionError: AppError? = null,
    val viewMode: CardFinderViewMode = CardFinderViewMode.BY_CARD,
)

@HiltViewModel
class CardFinderViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val findCardsInOtherDecks: FindCardsInOtherDecksUseCase,
    private val cardImages: CardImageSource,
    private val settings: CardFinderSettingsRepository,
) : ViewModel() {

    private val retryTrigger = RetryTrigger()
    private val isSwitchingDeck = MutableStateFlow(false)
    private val actionError = MutableStateFlow<AppError?>(null)

    private val content = retryTrigger.restartable {
        combine(findCardsInOtherDecks(), deckRepository.observeDeckSummaries()) { result, decks ->
            CardFinderContent(
                result = result,
                items = (result as? CardFinderResult.ForDeck)?.matches.orEmpty().map { match ->
                    CardFinderItem(match, cardImages.imageUrls(match.name, match.printing))
                },
                decks = decks,
            )
        }.asUiState(isEmpty = { it.result == CardFinderResult.NoDecks })
    }

    private val viewMode = savedStateHandle.getStateFlow(VIEW_MODE_KEY, CardFinderViewMode.BY_CARD.name)

    val uiState: StateFlow<CardFinderUiState> =
        combine(content, isSwitchingDeck, actionError, viewMode) { content, isSwitching, error, mode ->
            CardFinderUiState(content, isSwitching, error, CardFinderViewMode.valueOf(mode))
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CardFinderUiState())

    fun onDeckSelected(deckId: Long) {
        isSwitchingDeck.update { false }
        viewModelScope.launch {
            deckRepository.setActiveDeck(deckId).onFailure { error -> actionError.update { error } }
        }
    }

    fun onViewModeSelected(mode: CardFinderViewMode) {
        savedStateHandle[VIEW_MODE_KEY] = mode.name
    }

    fun onSameFormatOnlyChange(enabled: Boolean) {
        viewModelScope.launch {
            settings.setSameFormatOnly(enabled).onFailure { error -> actionError.update { error } }
        }
    }

    fun onSwitchDeckRequest() = isSwitchingDeck.update { true }

    fun onSwitchDeckDismiss() = isSwitchingDeck.update { false }

    fun onActionErrorShown() = actionError.update { null }

    fun onRetry() = retryTrigger.retry()

    private companion object {
        const val VIEW_MODE_KEY = "view_mode"
    }
}
