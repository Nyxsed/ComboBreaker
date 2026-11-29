package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.domain.cardfinder.CardMatch
import ru.nyxsed.combobreaker.core.domain.cardfinder.DeckCardFinder
import ru.nyxsed.combobreaker.core.domain.repository.CardFinderSettingsRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Decklist
import javax.inject.Inject

sealed interface CardFinderResult {
    /** The library is empty. */
    data object NoDecks : CardFinderResult

    data object NoActiveDeck : CardFinderResult

    /** Result for one active deck; its name and matches always belong together. */
    data class ForDeck(
        val deckId: Long,
        val deckName: String,
        /** How many other decks were searched. */
        val otherDeckCount: Int,
        /** The user asked to search only decks of [format]. */
        val sameFormatOnly: Boolean,
        val format: DeckFormat,
        /** There are other decks, whether they were searched or not. */
        val hasOtherDecks: Boolean,
        /** The active deck has cards in the counted sections. */
        val hasCards: Boolean,
        val matches: List<CardMatch>,
    ) : CardFinderResult
}

/**
 * Finds the active deck's cards in the other saved decks, locally.
 *
 * Everything is computed from one snapshot of all deck lists, which is emitted again after any
 * change (active deck, added, removed or edited decks). So a result can never combine one active
 * deck with matches calculated for another.
 */
class FindCardsInOtherDecksUseCase(
    private val deckRepository: DeckRepository,
    private val settings: CardFinderSettingsRepository,
    /** Where matching runs, off the main thread. */
    private val dispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(deckRepository: DeckRepository, settings: CardFinderSettingsRepository) :
        this(deckRepository, settings, Dispatchers.Default)

    operator fun invoke(): Flow<CardFinderResult> =
        combine(
            deckRepository.observeDecklists(DeckCardFinder.COUNTED_BOARDS),
            settings.sameFormatOnly,
            ::Pair,
        )
            // The DataStore also reports changes of other settings.
            .distinctUntilChanged()
            .map { (decklists, sameFormatOnly) -> search(decklists, sameFormatOnly) }
            .flowOn(dispatcher)

    private fun search(decklists: List<Decklist>, sameFormatOnly: Boolean): CardFinderResult {
        if (decklists.isEmpty()) return CardFinderResult.NoDecks
        val active = decklists.firstOrNull { it.isActive } ?: return CardFinderResult.NoActiveDeck
        val allOthers = decklists.filter { it.deckId != active.deckId }
        val others = if (sameFormatOnly) allOthers.filter { it.format == active.format } else allOthers
        return CardFinderResult.ForDeck(
            deckId = active.deckId,
            deckName = active.name,
            otherDeckCount = others.size,
            sameFormatOnly = sameFormatOnly,
            format = active.format,
            hasOtherDecks = allOthers.isNotEmpty(),
            hasCards = active.cards.any { it.board in DeckCardFinder.COUNTED_BOARDS },
            matches = DeckCardFinder.find(active, others),
        )
    }
}
