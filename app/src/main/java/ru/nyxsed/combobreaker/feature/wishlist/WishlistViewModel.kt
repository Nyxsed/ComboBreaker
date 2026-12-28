package ru.nyxsed.combobreaker.feature.wishlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceHistoryPoint
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import ru.nyxsed.combobreaker.core.domain.repository.MoxfieldWishlistRepository
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import ru.nyxsed.combobreaker.core.domain.usecase.NotifyWishlistScanUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshWishlistPricesUseCase
import ru.nyxsed.combobreaker.core.model.WishlistChanges
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** How often a linked Moxfield list is read again without a tap. */
private val AUTO_REFRESH_INTERVAL: Duration = Duration.ofDays(1)

/** The price history shown for one card; empty points while it is loading or not recorded yet. */
data class PriceHistoryUi(
    val cardName: String,
    val points: List<CardPriceHistoryPoint> = emptyList(),
)

/** The wish list: the cards the user means to buy, and the number of copies of each. */
@HiltViewModel
class WishlistViewModel @Inject constructor(
    private val wishlist: WishlistRepository,
    private val moxfield: MoxfieldWishlistRepository,
    private val priceCache: CardPriceCacheRepository,
    private val refreshPrices: RefreshWishlistPricesUseCase,
    private val notifyScan: NotifyWishlistScanUseCase,
    private val clock: Clock,
) : ViewModel() {

    val items: StateFlow<List<WishlistItem>> = wishlist.items
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The linked Moxfield wish list; `null` for a list kept only as text. */
    val source: StateFlow<WishlistSource?> = wishlist.source
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Cards added or removed in the app compared with the linked Moxfield list. */
    val changes: StateFlow<WishlistChanges> = wishlist.changes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WishlistChanges())

    /** Saved TOPdeck ranges by normalized card name; a card without a row has no price yet. */
    val prices: StateFlow<Map<String, CardPriceRanges>> = priceCache.observeAllRanges()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _query = MutableStateFlow("")
    /** The local filter of the list by card name. */
    val query: StateFlow<String> = _query.asStateFlow()

    private val _updatingPrices = MutableStateFlow(false)
    /** A price update is running; it can be stopped from the dialog or the snackbar. */
    val updatingPrices: StateFlow<Boolean> = _updatingPrices.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    /** The linked Moxfield list is being read. */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _linking = MutableStateFlow(false)
    /** A link is being checked and read. */
    val linking: StateFlow<Boolean> = _linking.asStateFlow()

    private val _error = MutableStateFlow<AppError?>(null)
    val error: StateFlow<AppError?> = _error.asStateFlow()

    private val _linkError = MutableStateFlow<AppError?>(null)
    val linkError: StateFlow<AppError?> = _linkError.asStateFlow()

    private val _added = Channel<String>(Channel.BUFFERED)
    /** One event with the card's name for every copy that reached the list; the card page toasts it. */
    val added: Flow<String> = _added.receiveAsFlow()

    private val _history = MutableStateFlow<PriceHistoryUi?>(null)
    /** The opened price history of a card; `null` when the dialog is closed. */
    val history: StateFlow<PriceHistoryUi?> = _history.asStateFlow()

    private var refreshJob: Job? = null
    private var linkJob: Job? = null
    private var priceJob: Job? = null
    private var historyJob: Job? = null
    private var priceRunId = 0

    fun onQueryChange(value: String) {
        _query.value = value
    }

    /**
     * Called when the screen is opened: a linked list is read again only if the last attempt was
     * at least a day ago. A failed attempt is remembered too, so it does not repeat on every open.
     */
    fun onOpened() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            val current = currentSource() ?: return@launch
            val lastAttempt = current.lastAttemptAt
            val now = clock.instant()
            if (lastAttempt != null && Duration.between(lastAttempt, now) < AUTO_REFRESH_INTERVAL) {
                return@launch
            }
            refresh(current)
        }
    }

    /** The top bar refresh: the linked list and its changed cards, or only prices in text mode. */
    fun onRefresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            val current = currentSource()
            if (current == null) {
                onRefreshPrices()
            } else {
                refresh(current)
            }
        }
    }

    /** Reads the linked list and replaces the local one with it, dropping app-only changes. */
    fun onOverwriteFromMoxfield() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            val current = currentSource() ?: return@launch
            refresh(current, overwrite = true)
        }
    }

    /** Links a Moxfield wish list by the link from its Share dialog. */
    fun onLink(link: String) {
        if (linkJob?.isActive == true) return
        // A refresh of the old link must not overwrite the new source afterwards.
        refreshJob?.cancel()
        _linkError.value = null
        linkJob = viewModelScope.launch {
            _linking.value = true
            try {
                val before = wishlist.items.firstOrNull().orEmpty()
                when (val result = moxfield.fetch(link)) {
                    is AppResult.Success -> {
                        when (val applied = wishlist.applySource(result.data.source, result.data.items)) {
                            is AppResult.Success -> {
                                val after = wishlist.items.firstOrNull().orEmpty()
                                startPriceUpdate(changedCards(before, after))
                            }
                            is AppResult.Failure -> _linkError.value = applied.error
                        }
                    }
                    is AppResult.Failure -> _linkError.value = result.error
                }
            } finally {
                _linking.value = false
            }
        }
    }

    /** Forgets the Moxfield link; the cards stay and become manual. */
    fun onUnlink() {
        linkJob?.cancel()
        refreshJob?.cancel()
        viewModelScope.launch {
            when (val result = wishlist.unlinkSource()) {
                is AppResult.Success -> Unit
                is AppResult.Failure -> _error.value = result.error
            }
        }
    }

    /** Adds one copy of the card; a card that is already listed gets one more copy. */
    fun onAdd(cardName: String) {
        viewModelScope.launch {
            when (val result = wishlist.add(cardName)) {
                is AppResult.Success -> _added.send(cardName)
                is AppResult.Failure -> _error.value = result.error
            }
        }
    }

    fun onMore(item: WishlistItem) = changeQuantity(item, item.quantity + 1)

    /** The last copy taken away removes the card from the list. */
    fun onLess(item: WishlistItem) = changeQuantity(item, item.quantity - 1)

    /**
     * Replaces the list with the cards of a text list that was read without unknown lines.
     * A text list is not kept in step with Moxfield, so an existing link is dropped.
     */
    fun onReplace(items: List<WishlistItem>) {
        linkJob?.cancel()
        refreshJob?.cancel()
        priceJob?.cancel()
        viewModelScope.launch {
            when (val result = wishlist.replaceAll(items)) {
                is AppResult.Success -> {
                    when (val unlink = wishlist.unlinkSource()) {
                        is AppResult.Success -> Unit
                        is AppResult.Failure -> _error.value = unlink.error
                    }
                }
                is AppResult.Failure -> _error.value = result.error
            }
        }
    }

    /** The button in the edit dialog: asks the shop for every card of the list. */
    fun onRefreshPrices() {
        startPriceUpdate(items.value.map { it.name })
    }

    /** Stops a price update started by the dialog or the top bar. */
    fun onStopPrices() {
        priceRunId++
        priceJob?.cancel()
        priceJob = null
        _updatingPrices.value = false
    }

    fun onErrorShown() {
        _error.value = null
    }

    fun onLinkErrorShown() {
        _linkError.value = null
    }

    /** Opens the saved price history of a card and follows it until it is closed. */
    fun onShowPriceHistory(cardName: String) {
        historyJob?.cancel()
        _history.value = PriceHistoryUi(cardName)
        historyJob = viewModelScope.launch {
            priceCache.observeHistory(cardName)
                .catch { cause ->
                    if (cause is AppException) {
                        _history.value = null
                        _error.value = cause.error
                    } else {
                        throw cause
                    }
                }
                .collect { points -> _history.value = PriceHistoryUi(cardName, points) }
        }
    }

    fun onDismissPriceHistory() {
        historyJob?.cancel()
        historyJob = null
        _history.value = null
    }

    private suspend fun currentSource(): WishlistSource? = try {
        wishlist.source.firstOrNull()
    } catch (e: AppException) {
        _error.value = e.error
        null
    }

    private suspend fun refresh(current: WishlistSource, overwrite: Boolean = false) {
        _refreshing.value = true
        try {
            // A failed attempt also waits a day before the next automatic one.
            val attemptedAt = Instant.ofEpochMilli(clock.millis())
            when (val marked = wishlist.markSourceAttempt(attemptedAt, current)) {
                is AppResult.Failure -> {
                    _error.value = marked.error
                    return
                }
                is AppResult.Success -> if (!marked.data) return
            }
            val before = wishlist.items.firstOrNull().orEmpty()
            when (val result = moxfield.fetch(current.url)) {
                is AppResult.Success -> {
                    val applied = if (overwrite) {
                        wishlist.overwriteFromSource(result.data.source, result.data.items)
                    } else {
                        wishlist.applySource(
                            result.data.source, result.data.items, current.copy(lastAttemptAt = attemptedAt),
                        )
                    }
                    when (applied) {
                        is AppResult.Success -> {
                            val after = wishlist.items.firstOrNull().orEmpty()
                            startPriceUpdate(changedCards(before, after))
                        }
                        is AppResult.Failure -> _error.value = applied.error
                    }
                }
                is AppResult.Failure -> _error.value = result.error
            }
        } finally {
            _refreshing.value = false
        }
    }

    private fun startPriceUpdate(cardNames: List<String>) {
        val names = cardNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (names.isEmpty()) return
        priceJob?.cancel()
        val run = ++priceRunId
        priceJob = viewModelScope.launch {
            _updatingPrices.value = true
            try {
                val update = refreshPrices(names)
                // One summary for all drops of this update.
                notifyScan(priceDrops = update.priceDrops)
                // A partly failed update still saves the prices it could get.
                if (update.failed > 0) _error.value = update.firstError ?: AppError.Storage
            } finally {
                if (run == priceRunId) _updatingPrices.value = false
            }
        }
    }

    /** Cards whose number of copies or printing changed, including the new ones. */
    private fun changedCards(before: List<WishlistItem>, after: List<WishlistItem>): List<String> {
        val previous = before.associateBy { CardNames.identityKey(it.name) }
        return after.filter { item ->
            val old = previous[CardNames.identityKey(item.name)]
            old == null || old.quantity != item.quantity || old.printing != item.printing
        }.map { it.name }
    }

    /** A change of the number of copies; the list itself keeps the change from the app. */
    private fun changeQuantity(item: WishlistItem, quantity: Int) {
        viewModelScope.launch {
            when (val result = wishlist.setQuantity(item.name, quantity)) {
                is AppResult.Success -> Unit
                is AppResult.Failure -> _error.value = result.error
            }
        }
    }
}
