package ru.nyxsed.combobreaker.feature.combos.list

import androidx.lifecycle.SavedStateHandle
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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.combo.ComboDeck
import ru.nyxsed.combobreaker.core.domain.combo.ComboFilter
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboProvider
import ru.nyxsed.combobreaker.core.domain.integration.IncompleteReason
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.usecase.DeckCombos
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveDeckCombosUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshDeckCombosUseCase
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

data class CombosData(
    val deck: Deck,
    val combos: DeckCombos,
) {
    val isCommanderFormat: Boolean get() = ComboDeck.isCommanderFormat(deck.format)

    /** The deck has cards that can be searched. */
    val hasCards: Boolean get() = !combos.query.isEmpty

    val hasCommander: Boolean get() = combos.query.commanders.isNotEmpty()

    fun count(category: ComboCategory): Int = combos.saved?.matches?.count { it.category == category } ?: 0

    /** Complete and one-piece-short combos are always offered; other categories only when present. */
    val categories: List<ComboCategory>
        get() = ComboCategory.entries.filter {
            it == ComboCategory.INCLUDED || it == ComboCategory.ALMOST_INCLUDED || count(it) > 0
        }

    /** Combos of one category only: categories are never mixed. */
    fun matches(category: ComboCategory): List<ComboMatch> =
        combos.saved?.matches?.filter { it.category == category }.orEmpty()
}

/** State of the latest search of a deck, made in this screen session. */
data class SearchStatus(
    val isSearching: Boolean = false,
    val error: AppError? = null,
    /** Why the result just saved is incomplete. */
    val incompleteReason: IncompleteReason? = null,
)

data class CombosUiState(
    /** `Empty`: there is no deck to show (the Combos tab without an active deck). */
    val content: UiState<CombosData> = UiState.Loading,
    val search: SearchStatus = SearchStatus(),
    val selectedCategory: ComboCategory = ComboCategory.INCLUDED,
    val providerName: String = "",
    val providerUrl: String = "",
    /**
     * The "Combos" tab: only combos the deck has in full, searchable by card. The deck page
     * shows every category.
     */
    val onlyComplete: Boolean = false,
    /** Text of the search by card name. */
    val cardQuery: String = "",
) {
    private val saved: List<ComboMatch>
        get() = (content as? UiState.Success)?.data?.combos?.saved?.matches.orEmpty()

    /** All complete combos of the deck. */
    val completeMatches: List<ComboMatch> get() = ComboFilter.complete(saved)

    /** Complete combos that use the searched card. */
    val visibleCompleteMatches: List<ComboMatch> get() = ComboFilter.withCard(completeMatches, cardQuery)
}

/**
 * Combos of a deck: of the deck page it is on (`deckId` navigation argument) or, without one,
 * of the active deck.
 *
 * A search is sent automatically only when a Commander deck has no cached result, once per deck
 * while this ViewModel lives. Everything else (outdated cache, other formats, retry) is manual.
 */
@HiltViewModel
class CombosViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val observeDeckCombos: ObserveDeckCombosUseCase,
    private val refreshDeckCombos: RefreshDeckCombosUseCase,
    private val provider: ComboProvider,
) : ViewModel() {

    private val fixedDeckId: Long? = savedStateHandle.get<Long>(DECK_ID_ARGUMENT)

    private val retryTrigger = RetryTrigger()
    private val searches = MutableStateFlow<Map<Long, SearchStatus>>(emptyMap())
    private val selectedCategory = MutableStateFlow(ComboCategory.INCLUDED)
    private val autoSearched = mutableSetOf<Long>()

    /** The search text belongs to one deck: another deck starts without it. */
    private val cardQuery = MutableStateFlow(CardQuery())

    private val content: Flow<UiState<CombosData>> = retryTrigger.restartable {
        observeData().asUiState().map { state ->
            when (state) {
                is UiState.Success -> state.data?.let { UiState.Success(it) } ?: UiState.Empty
                is UiState.Error -> state
                UiState.Loading -> UiState.Loading
                UiState.Empty -> UiState.Empty
            }
        }
    }.onEach { state -> if (state is UiState.Success) searchIfNeverSearched(state.data) }

    val uiState: StateFlow<CombosUiState> =
        combine(content, searches, selectedCategory, cardQuery) { content, searches, category, query ->
            val deckId = (content as? UiState.Success)?.data?.deck?.id
            CombosUiState(
                content = content,
                search = searches[deckId] ?: SearchStatus(),
                selectedCategory = category,
                providerName = provider.providerName,
                providerUrl = provider.websiteUrl,
                onlyComplete = fixedDeckId == null,
                cardQuery = if (query.deckId == deckId) query.text else "",
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CombosUiState())

    fun onCategorySelected(category: ComboCategory) = selectedCategory.update { category }

    /** Filters the loaded results on the device; nothing is requested. */
    fun onCardQueryChange(text: String) {
        val deckId = (uiState.value.content as? UiState.Success)?.data?.deck?.id ?: return
        cardQuery.update { CardQuery(deckId, text) }
    }

    /** Manual search or update. */
    fun onRefresh() {
        val deckId = (uiState.value.content as? UiState.Success)?.data?.deck?.id ?: return
        search(deckId)
    }

    fun onRetryLoading() = retryTrigger.retry()

    private fun searchIfNeverSearched(data: CombosData) {
        if (data.combos.saved == null && data.isCommanderFormat && data.hasCards && autoSearched.add(data.deck.id)) {
            search(data.deck.id)
        }
    }

    private fun search(deckId: Long) {
        if (searches.value[deckId]?.isSearching == true) return
        setStatus(deckId, SearchStatus(isSearching = true))
        viewModelScope.launch {
            val status = when (val result = refreshDeckCombos(deckId)) {
                is AppResult.Success -> SearchStatus(incompleteReason = result.data)
                is AppResult.Failure -> SearchStatus(error = result.error)
            }
            setStatus(deckId, status)
        }
    }

    private fun setStatus(deckId: Long, status: SearchStatus) = searches.update { it + (deckId to status) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeData(): Flow<CombosData?> {
        val deck: Flow<Deck?> = if (fixedDeckId == null) {
            deckRepository.observeActiveDeck()
        } else {
            deckRepository.observeDeck(fixedDeckId).map { it ?: throw AppException(AppError.NotFound) }
        }
        return deck.distinctUntilChanged().flatMapLatest { current ->
            if (current == null) {
                flowOf(null)
            } else {
                observeDeckCombos(current.id).map { CombosData(current, it) }
            }
        }
    }

    private data class CardQuery(val deckId: Long? = null, val text: String = "")

    private companion object {
        /** Argument name of `DeckDetailsRoute`. */
        const val DECK_ID_ARGUMENT = "deckId"
    }
}
