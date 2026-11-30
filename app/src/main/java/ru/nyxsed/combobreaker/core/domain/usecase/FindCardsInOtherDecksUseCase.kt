package ru.nyxsed.combobreaker.core.domain.usecase

import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.domain.cardfinder.CardMatch
import ru.nyxsed.combobreaker.core.domain.cardfinder.DeckCardFinder
import ru.nyxsed.combobreaker.core.domain.deck.CardTypeCategory
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.repository.CardFinderSettingsRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Decklist

/** Result for one deck; its name and matches always belong together. */
data class CardFinderResult(
    val deckId: Long,
    val deckName: String,
    /** How many other decks were searched. */
    val otherDeckCount: Int,
    /** The user asked to search only decks of [format]. */
    val sameFormatOnly: Boolean,
    val format: DeckFormat,
    /** The user asked to search basic lands too. */
    val includeBasicLands: Boolean,
    /** There are other decks, whether they were searched or not. */
    val hasOtherDecks: Boolean,
    /** The deck has cards in the counted sections. */
    val hasCards: Boolean,
    val matches: List<CardMatch>,
)

/**
 * Finds a deck's cards in the other saved decks, locally.
 *
 * Everything is computed from one snapshot of all deck lists, which is emitted again after any
 * change (added, removed or edited decks). So a result can never combine one state of a deck
 * with matches calculated for another.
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

    operator fun invoke(deckId: Long): Flow<CardFinderResult> =
        combine(
            deckRepository.observeDecklists(DeckCardFinder.COUNTED_BOARDS),
            settings.sameFormatOnly,
            settings.includeBasicLands,
            ::Triple,
        )
            // The DataStore also reports changes of other settings.
            .distinctUntilChanged()
            .map { (decklists, sameFormatOnly, includeBasicLands) ->
                search(deckId, decklists, sameFormatOnly, includeBasicLands)
            }
            .flowOn(dispatcher)

    private fun search(
        deckId: Long,
        decklists: List<Decklist>,
        sameFormatOnly: Boolean,
        includeBasicLands: Boolean,
    ): CardFinderResult {
        val own = decklists.firstOrNull { it.deckId == deckId } ?: throw AppException(AppError.NotFound)
        val allOthers = decklists.filter { it.deckId != deckId }
        val others = if (sameFormatOnly) allOthers.filter { it.format == own.format } else allOthers
        // The search starts from this deck, so leaving the lands out of it is enough.
        val searched = if (includeBasicLands) {
            own
        } else {
            own.copy(cards = own.cards.filterNot { CardTypeCategory.isBasicLand(it.card) })
        }
        return CardFinderResult(
            deckId = deckId,
            deckName = own.name,
            otherDeckCount = others.size,
            sameFormatOnly = sameFormatOnly,
            format = own.format,
            includeBasicLands = includeBasicLands,
            hasOtherDecks = allOthers.isNotEmpty(),
            hasCards = own.cards.any { it.board in DeckCardFinder.COUNTED_BOARDS },
            matches = DeckCardFinder.find(searched, others),
        )
    }
}
