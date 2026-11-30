package ru.nyxsed.combobreaker.feature.metagame

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.FormatMetagame
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

/** A format of the list; [metagame] is `null` if nothing is written for it. */
data class MetagameRow(val format: DeckFormat, val metagame: FormatMetagame?)

data class MetagameList(
    /** Formats of the saved decks and formats with a metagame. */
    val rows: List<MetagameRow>,
    /** The remaining formats, which can be filled in too. */
    val otherFormats: List<DeckFormat>,
)

@HiltViewModel
class MetagameListViewModel @Inject constructor(
    deckRepository: DeckRepository,
    metagameRepository: MetagameRepository,
) : ViewModel() {

    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<MetagameList>> = retryTrigger.restartable {
        combine(
            deckRepository.observeDeckSummaries(),
            metagameRepository.observeMetagames(),
        ) { decks, metagames ->
            val written = metagames.associateBy { it.format }
            val deckFormats = decks.mapTo(mutableSetOf()) { it.deck.format }
            val (listed, others) = DeckFormat.entries.partition { it in deckFormats || it in written }
            MetagameList(listed.map { MetagameRow(it, written[it]) }, others)
        }.asUiState()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()
}
