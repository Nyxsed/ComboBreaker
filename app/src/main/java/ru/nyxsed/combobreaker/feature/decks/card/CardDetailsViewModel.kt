package ru.nyxsed.combobreaker.feature.decks.card

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardPricesUseCase
import ru.nyxsed.combobreaker.core.domain.repository.CardRepository
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshCardDataUseCase
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.domain.repository.ComboRepository
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardUsage
import ru.nyxsed.combobreaker.core.domain.matchup.sideboardUsage
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.domain.price.CardPrices
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

/** A card and all its entries (sections) inside one deck. */
data class CardDetails(
    val card: Card,
    /**
     * Entries in [ru.nyxsed.combobreaker.core.model.DeckBoard] order; empty for a combo card the
     * deck does not list.
     */
    val entries: List<DeckCard>,
    /** Picture given by the combo database, for a card the deck does not list. */
    val comboImageUrl: String? = null,
    /** Official rulings of the card, newest first; they are loaded by updating the deck's card data. */
    val rulings: List<CardRuling> = emptyList(),
    /**
     * The matchups that bring the card in from the sideboard of the deck. `null` when the card is
     * not in the deck's sideboard (or the matchups cannot be read): nothing is shown then.
     */
    val sideboardUsage: SideboardUsage? = null,
    /** The printing of a card read from Scryfall; a deck card has the ones of its entries. */
    val printing: CardPrinting = CardPrinting.Unknown,
    /** A card read from Scryfall outside any deck, for reading only. */
    val isPreview: Boolean = false,
)

/** The search for the card's price, which starts only when the user asks. */
sealed interface CardPricesState {
    data object Idle : CardPricesState
    data object Loading : CardPricesState
    data class Loaded(val prices: CardPrices) : CardPricesState
    data class Failed(val error: AppError) : CardPricesState
}

/**
 * Names of the navigation arguments, shared by the card details routes of all tabs. Either
 * [CARD_ID] points to a card of the deck, or [COMBO_ID] and the card's identifiers point to a
 * card of a combo that the deck does not list.
 */
object CardDetailsArguments {
    const val DECK_ID = "deckId"
    const val CARD_ID = "cardId"
    const val COMBO_ID = "comboId"
    const val COMBO_CARD_NAME = "cardName"
    const val ORACLE_ID = "oracleId"
}

@HiltViewModel
class CardDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val comboRepository: ComboRepository,
    private val cardRepository: CardRepository,
    private val matchupRepository: MatchupRepository,
    private val refreshCardData: RefreshCardDataUseCase,
    private val findCardPrices: FindCardPricesUseCase,
) : ViewModel() {

    private val deckId: Long = checkNotNull(savedStateHandle[CardDetailsArguments.DECK_ID])
    private val cardId: Long = savedStateHandle[CardDetailsArguments.CARD_ID] ?: 0
    private val comboId: String? = savedStateHandle[CardDetailsArguments.COMBO_ID]
    private val comboCardName: String? = savedStateHandle[CardDetailsArguments.COMBO_CARD_NAME]
    private val oracleId: String? = savedStateHandle[CardDetailsArguments.ORACLE_ID]

    private val retryTrigger = RetryTrigger()

    init {
        refreshWhatIsMissing()
    }

    /**
     * Data and rulings of a card of the deck are loaded from Scryfall when the page opens, if they
     * never were. Failures are silent: the page shows what is stored.
     */
    private fun refreshWhatIsMissing() {
        if (cardId <= 0) return
        viewModelScope.launch {
            val entries = try {
                deckRepository.observeDeckCards(deckId).first().filter { it.card.id == cardId }
            } catch (e: AppException) {
                return@launch
            }
            // Tokens are not looked up: their names are not unique.
            val card = entries.firstOrNull { it.board != DeckBoard.TOKENS }?.card ?: return@launch
            if (card.scryfallSyncedAt == null || card.rulingsSyncedAt == null) refreshCardData.refreshCard(card)
        }
    }

    val uiState: StateFlow<UiState<CardDetails>> =
        retryTrigger.restartable { observeDetails().asUiState() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()

    private val _prices = MutableStateFlow<CardPricesState>(CardPricesState.Idle)
    val prices: StateFlow<CardPricesState> = _prices.asStateFlow()
    private var priceSearch: Job? = null

    /** Looks the card up in the shop. A search that is still running is not started twice. */
    fun onFindPrices() {
        if (priceSearch?.isActive == true) return
        val name = (uiState.value as? UiState.Success)?.data?.card?.name ?: return
        _prices.value = CardPricesState.Loading
        priceSearch = viewModelScope.launch {
            _prices.value = when (val result = findCardPrices(name)) {
                is AppResult.Success -> CardPricesState.Loaded(result.data)
                is AppResult.Failure -> CardPricesState.Failed(result.error)
            }
        }
    }

    private fun observeDetails(): Flow<CardDetails> =
        if (cardId > 0 || comboId == null) observeDeckCard() else observeComboCard(comboId)

    private fun observeDeckCard(): Flow<CardDetails> =
        combine(
            deckRepository.observeDeckCards(deckId),
            cardRepository.observeRulings(cardId),
            observeSideboardUsage(),
        ) { cards, rulings, usage ->
            val entries = cards.filter { it.card.id == cardId }.sortedBy { it.board.ordinal }
            if (entries.isEmpty()) throw AppException(AppError.NotFound)
            CardDetails(
                card = entries.first().card,
                entries = entries,
                rulings = rulings,
                // Only a card of the deck's sideboard has a place in the matchups.
                sideboardUsage = usage?.takeIf { entries.any { it.board == DeckBoard.SIDEBOARD } },
            )
        }

    /** Where the card is brought in; `null` if the matchups cannot be read: the page works without them. */
    private fun observeSideboardUsage(): Flow<SideboardUsage?> =
        matchupRepository.observeDeckMatchups(deckId)
            .map<_, SideboardUsage?> { plans -> plans.sideboardUsage()[cardId] ?: SideboardUsage.Unused }
            .catch { emit(null) }

    private fun observeComboCard(comboId: String): Flow<CardDetails> =
        comboRepository.observeMatch(deckId, comboId).map { match ->
            val cards = match?.combo?.cards.orEmpty()
            val card = find(cards) ?: throw AppException(AppError.NotFound)
            CardDetails(
                card = Card(id = 0, name = card.name, oracleId = card.oracleId, typeLine = card.typeLine),
                entries = emptyList(),
                comboImageUrl = card.imageUrl,
            )
        }

    /** By Oracle ID when known, so a card is never confused with another one of a similar name. */
    private fun find(cards: List<ComboCard>): ComboCard? =
        if (oracleId != null) {
            cards.firstOrNull { it.oracleId == oracleId }
        } else {
            cards.firstOrNull { it.name == comboCardName }
        }
}
