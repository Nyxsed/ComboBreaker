package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.domain.cardfinder.CardMatch
import ru.nyxsed.combobreaker.core.domain.cardfinder.DeckCardFinder
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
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
    /** Where matching runs, off the main thread. */
    private val dispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(deckRepository: DeckRepository) : this(deckRepository, Dispatchers.Default)

    operator fun invoke(): Flow<CardFinderResult> =
        deckRepository.observeDecklists(DeckCardFinder.COUNTED_BOARDS)
            .distinctUntilChanged()
            .map(::search)
            .flowOn(dispatcher)

    private fun search(decklists: List<Decklist>): CardFinderResult {
        if (decklists.isEmpty()) return CardFinderResult.NoDecks
        val active = decklists.firstOrNull { it.isActive } ?: return CardFinderResult.NoActiveDeck
        val others = decklists.filter { it.deckId != active.deckId }
        return CardFinderResult.ForDeck(
            deckId = active.deckId,
            deckName = active.name,
            otherDeckCount = others.size,
            hasCards = active.cards.any { it.board in DeckCardFinder.COUNTED_BOARDS },
            matches = DeckCardFinder.find(active, others),
        )
    }
}
