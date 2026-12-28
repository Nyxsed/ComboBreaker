package ru.nyxsed.combobreaker.core.domain.deck

import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import javax.inject.Inject
import kotlin.random.Random

/**
 * Chooses the face card(s) of a deck: the picture that represents it.
 *
 * The choice is stored with the deck, so this runs only when a deck is saved or has no face yet.
 * A stored choice is kept while its cards are in the deck, which also keeps a future manual choice.
 *
 * Rules for a new choice:
 * 1. a deck with commanders: the commander, or two of them (e.g. partners);
 * 2. otherwise: the non-land card of the main deck with the most copies, one of them at random
 *    on a tie;
 * 3. no such card: no face (a placeholder is shown).
 */
class DeckFaceCardSelector(private val random: Random) {

    @Inject
    constructor() : this(Random.Default)

    /**
     * @param cards all entries of the deck.
     * @param current card ids of the stored face, if any.
     * @return card ids of the face: empty, one, or two for a pair of commanders.
     */
    fun select(cards: List<DeckCard>, current: List<Long> = emptyList()): List<Long> {
        val present = cards.filter { isCandidate(it) }
        if (current.isNotEmpty() && current.all { id -> present.any { it.card.id == id } }) return current

        val commanders = present.filter { it.board == DeckBoard.COMMANDER }
            .sortedWith(compareBy<DeckCard> { it.card.name.lowercase() }.thenBy { it.card.id })
            .map { it.card.id }
            .distinct()
        if (commanders.isNotEmpty()) return commanders.take(MAX_FACE_CARDS)

        // Different printings of a card are one card: their copies are added up.
        val copies = present.filter { it.board == DeckBoard.MAIN && !CardTypeCategory.isLand(it.card) }
            .groupBy { it.card.id }
            .mapValues { (_, entries) -> entries.sumOf { it.quantity } }
        val most = copies.values.maxOrNull() ?: return emptyList()
        return listOf(copies.filterValues { it == most }.keys.sorted().random(random))
    }

    companion object {
        const val MAX_FACE_CARDS = 2

        /** Sections whose cards can be a face card; tokens and extra sections do not count. */
        val FACE_CARD_BOARDS = setOf(
            DeckBoard.COMMANDER,
            DeckBoard.COMPANION,
            DeckBoard.SIGNATURE_SPELLS,
            DeckBoard.MAIN,
            DeckBoard.SIDEBOARD,
        )

        /** Whether the entry can represent the deck: a card of its sections, not a token. */
        fun isCandidate(card: DeckCard): Boolean = card.board in FACE_CARD_BOARDS && card.quantity > 0
    }
}
