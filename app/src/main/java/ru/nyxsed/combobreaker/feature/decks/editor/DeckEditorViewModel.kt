package ru.nyxsed.combobreaker.feature.decks.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.card.ScryfallFormats
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.decks.navigation.DeckEditorRoute
import ru.nyxsed.combobreaker.feature.decks.validation.DeckValidation
import ru.nyxsed.combobreaker.feature.decks.validation.DeckValidator
import ru.nyxsed.combobreaker.feature.decks.validation.FormatRules
import javax.inject.Inject

/** One line of the deck being edited: a card in a section. */
data class EditorEntry(
    val card: Card,
    val board: DeckBoard,
    val quantity: Int,
    val printing: CardPrinting,
    /** What Scryfall said of a card found by search; saved with the card. `null` for a card the deck had. */
    val newData: ImportedCardData? = null,
    /** Sideboard plans never take the card out of the main deck. */
    val isProtected: Boolean = false,
) {
    /** The same card in the same section is one line, whichever way its name is written. */
    val key: String get() = CardNames.identityKey(card.name) + "|" + board.name
}

enum class EditorTab { DECK, SEARCH }

sealed interface EditorSearch {
    data object Idle : EditorSearch
    data object Loading : EditorSearch
    data object NothingFound : EditorSearch
    data class Failed(val error: AppError) : EditorSearch
    data class Results(
        val cards: List<ScryfallCard>,
        val total: Int,
        val hasMore: Boolean,
        val isLoadingMore: Boolean = false,
    ) : EditorSearch
}

data class DeckEditorUiState(
    val isLoading: Boolean = true,
    val loadError: AppError? = null,
    val deckName: String = "",
    val format: DeckFormat = DeckFormat.OTHER,
    val entries: List<EditorEntry> = emptyList(),
    val validation: DeckValidation = DeckValidation(),
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: AppError? = null,
    /** The cards are saved; the screen should close. */
    val isSaved: Boolean = false,
    val tab: EditorTab = EditorTab.DECK,
    val query: String = "",
    /** Search only for cards the deck's format allows. */
    val onlyLegal: Boolean = true,
    /** Section the cards added from the search go to. */
    val targetBoard: DeckBoard = DeckBoard.MAIN,
    val search: EditorSearch = EditorSearch.Idle,
    val isConfirmingDiscard: Boolean = false,
    /** Saving a deck that breaks the format's rules asks for a second tap. */
    val isConfirmingSave: Boolean = false,
) {
    /** The sections cards can be added to in this deck's format. */
    val boardOptions: List<DeckBoard>
        get() {
            val rules = FormatRules.of(format)
            return buildList {
                add(DeckBoard.MAIN)
                add(DeckBoard.SIDEBOARD)
                if (rules.commanders != null) add(DeckBoard.COMMANDER)
                if (rules.needsSignatureSpell) add(DeckBoard.SIGNATURE_SPELLS)
            }
        }

    fun quantityOf(card: ScryfallCard): Int =
        entries.filter { CardNames.identityKey(it.card.name) == CardNames.identityKey(card.name) }.sumOf { it.quantity }
}

/** The sections the editor shows and saves; tokens, attractions and the like are left as they are. */
internal val EDITABLE_BOARDS = listOf(
    DeckBoard.COMMANDER,
    DeckBoard.COMPANION,
    DeckBoard.SIGNATURE_SPELLS,
    DeckBoard.MAIN,
    DeckBoard.SIDEBOARD,
)

@HiltViewModel
class DeckEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val cardDataSource: CardDataSource,
) : ViewModel() {

    private val deckId: Long = savedStateHandle.toRoute<DeckEditorRoute>().deckId

    private val _uiState = MutableStateFlow(DeckEditorUiState())
    val uiState: StateFlow<DeckEditorUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var page = 1

    init {
        load()
    }

    fun onRetry() = load()

    private fun load() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val deck = deckRepository.observeDeck(deckId).first() ?: throw AppException(AppError.NotFound)
                val entries = deckRepository.observeDeckCards(deckId).first()
                    .filter { it.board in EDITABLE_BOARDS }
                    .map { EditorEntry(it.card, it.board, it.quantity, it.printing, isProtected = it.isProtected) }
                _uiState.update { it.copy(isLoading = false, deckName = deck.name, format = deck.format, entries = entries.sorted()) }
                revalidate()
            } catch (e: AppException) {
                _uiState.update { it.copy(isLoading = false, loadError = e.error) }
            }
        }
    }

    fun onTabSelected(tab: EditorTab) = _uiState.update { it.copy(tab = tab) }

    fun onQuantityChange(key: String, delta: Int) = changeEntries { entries ->
        entries.mapNotNull { if (it.key == key) it.copy(quantity = it.quantity + delta).takeIf { e -> e.quantity > 0 } else it }
    }

    fun onRemove(key: String) = changeEntries { entries -> entries.filterNot { it.key == key } }

    /** Marks a main deck card as one a sideboard plan must never take out, or clears the mark. */
    fun onProtectionChange(key: String, value: Boolean) = changeEntries { entries ->
        entries.map { if (it.key == key && it.board == DeckBoard.MAIN) it.copy(isProtected = value) else it }
    }

    fun onAdd(card: ScryfallCard) = changeEntries { entries ->
        val board = _uiState.value.targetBoard
        merge(
            entries,
            EditorEntry(
                card = card.toCard(),
                board = board,
                quantity = 1,
                printing = card.printing,
                newData = card.data,
            ),
        )
    }

    private fun merge(entries: List<EditorEntry>, added: EditorEntry): List<EditorEntry> {
        val existing = entries.firstOrNull { it.key == added.key } ?: return entries + added
        return entries.map { if (it.key == added.key) it.copy(quantity = it.quantity + added.quantity) else it }
    }

    private fun changeEntries(change: (List<EditorEntry>) -> List<EditorEntry>) {
        _uiState.update { it.copy(entries = change(it.entries).sorted(), isDirty = true, saveError = null) }
        revalidate()
    }

    private fun revalidate() = _uiState.update { state ->
        state.copy(
            validation = DeckValidator.validate(
                state.format,
                state.entries.map { DeckCard(it.card, it.quantity, it.board) },
            ),
        )
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(search = EditorSearch.Idle) }
            return
        }
        // Waits for the user to stop typing, so that each letter is not a request.
        startSearch(SEARCH_DELAY_MILLIS)
    }

    /** The keyboard's search key: no waiting. */
    fun onSearchNow() {
        if (_uiState.value.query.isBlank()) return
        searchJob?.cancel()
        startSearch(0)
    }

    fun onOnlyLegalChange(value: Boolean) {
        _uiState.update { it.copy(onlyLegal = value) }
        onSearchNow()
    }

    fun onTargetBoardChange(board: DeckBoard) = _uiState.update { it.copy(targetBoard = board) }

    private fun startSearch(delayMillis: Long) {
        _uiState.update { it.copy(search = EditorSearch.Loading) }
        page = 1
        searchJob = viewModelScope.launch {
            delay(delayMillis)
            val state = _uiState.value
            val result = cardDataSource.search(searchText(state), page = 1)
            _uiState.update {
                it.copy(
                    search = when (result) {
                        is AppResult.Failure -> EditorSearch.Failed(result.error)
                        is AppResult.Success -> result.data.let { found ->
                            if (found.cards.isEmpty()) {
                                EditorSearch.NothingFound
                            } else {
                                EditorSearch.Results(found.cards, found.totalCards, found.hasMore)
                            }
                        }
                    },
                )
            }
        }
    }

    fun onLoadMore() {
        val current = _uiState.value.search as? EditorSearch.Results ?: return
        if (!current.hasMore || current.isLoadingMore) return
        _uiState.update { it.copy(search = current.copy(isLoadingMore = true)) }
        searchJob = viewModelScope.launch {
            val state = _uiState.value
            when (val result = cardDataSource.search(searchText(state), page = page + 1)) {
                is AppResult.Failure -> _uiState.update { it.copy(search = current.copy(isLoadingMore = false)) }
                is AppResult.Success -> {
                    page++
                    _uiState.update {
                        it.copy(
                            search = EditorSearch.Results(
                                cards = current.cards + result.data.cards,
                                total = result.data.totalCards,
                                hasMore = result.data.hasMore,
                            ),
                        )
                    }
                }
            }
        }
    }

    /** The user's text; with the format filter it is wrapped, so that an `or` in it stays inside. */
    private fun searchText(state: DeckEditorUiState): String {
        val key = ScryfallFormats.key(state.format)
        return if (state.onlyLegal && key != null) "(${state.query.trim()}) f:$key" else state.query.trim()
    }

    fun onSaveRequest() {
        val state = _uiState.value
        if (!state.isDirty || state.isSaving) return
        if (state.validation.errors.isNotEmpty()) {
            _uiState.update { it.copy(isConfirmingSave = true) }
        } else {
            save()
        }
    }

    fun onSaveConfirm() {
        _uiState.update { it.copy(isConfirmingSave = false) }
        save()
    }

    fun onSaveDismiss() = _uiState.update { it.copy(isConfirmingSave = false) }

    private fun save() {
        val state = _uiState.value
        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            val cards = state.entries.map {
                ImportedDeckCard(
                    cardName = it.card.name,
                    quantity = it.quantity,
                    board = it.board,
                    printing = it.printing,
                    cardData = it.newData,
                    isProtected = it.isProtected,
                )
            }
            val result = deckRepository.updateDeckCards(deckId, cards, EDITABLE_BOARDS.toSet())
            _uiState.update {
                when (result) {
                    is AppResult.Success -> it.copy(isSaving = false, isDirty = false, isSaved = true)
                    is AppResult.Failure -> it.copy(isSaving = false, saveError = result.error)
                }
            }
        }
    }

    fun onSaveErrorShown() = _uiState.update { it.copy(saveError = null) }

    /** Leaving with unsaved changes asks first. Returns whether the screen may close now. */
    fun onBackRequest(): Boolean {
        if (!_uiState.value.isDirty) return true
        _uiState.update { it.copy(isConfirmingDiscard = true) }
        return false
    }

    fun onDiscardDismiss() = _uiState.update { it.copy(isConfirmingDiscard = false) }

    private fun List<EditorEntry>.sorted(): List<EditorEntry> =
        sortedWith(compareBy<EditorEntry> { it.board.ordinal }.thenBy { it.card.name.lowercase() })

    private fun ScryfallCard.toCard(): Card = Card(
        id = 0,
        name = name,
        oracleId = data.oracleId,
        manaCost = data.manaCost,
        manaValue = data.manaValue,
        typeLine = data.typeLine,
        oracleText = data.oracleText,
        colors = data.colors,
        colorIdentity = data.colorIdentity,
        layout = data.layout,
        power = data.power,
        toughness = data.toughness,
        legalities = data.legalities,
    )

    private companion object {
        const val SEARCH_DELAY_MILLIS = 500L
    }
}
