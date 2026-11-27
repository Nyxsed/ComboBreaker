package ru.nyxsed.combobreaker.core.domain.cardfinder

import ru.nyxsed.combobreaker.core.domain.card.CardIdentity
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.Decklist

/** A card of the active deck that other saved deck lists contain too. */
data class CardMatch(
    /** Stable key of the match within the active deck. */
    val cardId: Long,
    /** Name as written in the active deck. */
    val name: String,
    /** Printing in the active deck (the first section that has one), for the picture. */
    val printing: CardPrinting,
    /** Where the active deck has the card. */
    val activeLocations: List<CardLocation>,
    /** Other decks listing the card, ordered by name. Never empty. */
    val otherDecks: List<DeckOccurrence>,
) {
    /**
     * The most prominent section of the card in the active deck, in [DeckBoard] order: a card of
     * both the main deck and the sideboard belongs to the main deck.
     */
    val activeBoard: DeckBoard get() = activeLocations.first().board
}

/** The other way round: one other deck and every card of the active deck that it lists. */
data class DeckMatches(
    val deckId: Long,
    val deckName: String,
    /** Never empty; in the order of the matches. */
    val cards: List<DeckMatchCard>,
)

data class DeckMatchCard(
    val match: CardMatch,
    /** Sections of the card in that deck. */
    val locations: List<CardLocation>,
)

/** One other deck. Quantities are never added up across decks. */
data class DeckOccurrence(
    val deckId: Long,
    val deckName: String,
    /** One entry per section, in [DeckBoard] order. */
    val locations: List<CardLocation>,
)

data class CardLocation(
    val board: DeckBoard,
    /** Copies listed in this section. */
    val quantity: Int,
    /** Printings listed in this section, if the import provided them. */
    val printings: List<CardPrinting>,
)

/**
 * "In which of my other decks are the cards of my active deck?" Pure function of saved deck lists.
 *
 * The search always starts from the active deck: a card it does not have is never reported, even
 * if several other decks share it. A deck list says nothing about where physical cards are.
 */
object DeckCardFinder {

    /** Sections that hold the cards of a deck; maybeboard and extra decks are not counted. */
    val COUNTED_BOARDS: Set<DeckBoard> =
        setOf(DeckBoard.COMMANDER, DeckBoard.COMPANION, DeckBoard.MAIN, DeckBoard.SIDEBOARD)

    /**
     * @param others the other decks; a list with the id of [active] is ignored.
     * @return matches ordered by the card's section in the active deck (commander, companion,
     *   main deck, sideboard), then by name.
     */
    fun find(active: Decklist, others: List<Decklist>): List<CardMatch> {
        val otherEntries = others
            .filter { it.deckId != active.deckId }
            .flatMap { deck -> deck.countedCards().map { Entry(deck, it, CardIdentity.of(it.card)) } }
        val index = EntryIndex(otherEntries)

        return groupSameCards(active.countedCards())
            .mapNotNull { group ->
                val found = group.identities
                    .flatMap { identity -> index.candidates(identity).filter { identity.isSameCard(it.identity) } }
                    .distinct()
                if (found.isEmpty()) null else group.toMatch(found)
            }
            .sortedWith(
                compareBy<CardMatch> { it.activeBoard }.thenBy { it.name.lowercase() }.thenBy { it.cardId },
            )
    }

    /** The result of [find] by deck: decks ordered by name, cards in the order of [matches]. */
    fun groupByDeck(matches: List<CardMatch>): List<DeckMatches> =
        matches
            .flatMap { match -> match.otherDecks.map { deck -> deck to DeckMatchCard(match, deck.locations) } }
            .groupBy({ (deck, _) -> deck.deckId to deck.deckName }, { (_, card) -> card })
            .map { (deck, cards) -> DeckMatches(deck.first, deck.second, cards) }
            .sortedWith(compareBy<DeckMatches> { it.deckName.lowercase() }.thenBy { it.deckId })

    private fun Decklist.countedCards() = cards.filter { it.board in COUNTED_BOARDS && it.quantity > 0 }

    private class Entry(val deck: Decklist, val deckCard: DeckCard, val identity: CardIdentity)

    /** Looks entries up by any identifier, so that matching does not compare every pair. */
    private class EntryIndex(entries: List<Entry>) {
        private val byKey: Map<String, List<Entry>> =
            entries.flatMap { entry -> keys(entry.identity).map { it to entry } }
                .groupBy({ it.first }, { it.second })

        fun candidates(identity: CardIdentity): List<Entry> =
            keys(identity).flatMap { byKey[it].orEmpty() }

        private fun keys(identity: CardIdentity): List<String> = buildList {
            identity.oracleId?.let { add("oracle|${it.lowercase()}") }
            identity.sourceKey?.let { add("source|$it") }
            identity.nameKeys.forEach { add("name|$it") }
        }
    }

    /** Entries of the active deck that are the same card (e.g. main deck and sideboard). */
    private class Group(val cards: MutableList<DeckCard>, val identities: MutableList<CardIdentity>)

    private fun groupSameCards(cards: List<DeckCard>): List<Group> {
        val groups = mutableListOf<Group>()
        cards.sortedBy { it.board.ordinal }.forEach { card ->
            val identity = CardIdentity.of(card.card)
            val group = groups.firstOrNull { group -> group.identities.any { it.isSameCard(identity) } }
            if (group == null) {
                groups += Group(mutableListOf(card), mutableListOf(identity))
            } else {
                group.cards += card
                group.identities += identity
            }
        }
        return groups
    }

    private fun Group.toMatch(found: List<Entry>): CardMatch {
        val first = cards.first()
        return CardMatch(
            cardId = first.card.id,
            name = first.card.name,
            printing = cards.firstOrNull { !it.printing.isUnknown }?.printing ?: CardPrinting.Unknown,
            activeLocations = cards.toLocations(),
            otherDecks = found
                .groupBy { it.deck.deckId }
                .map { (deckId, entries) ->
                    DeckOccurrence(deckId, entries.first().deck.name, entries.map { it.deckCard }.toLocations())
                }
                .sortedWith(compareBy<DeckOccurrence> { it.deckName.lowercase() }.thenBy { it.deckId }),
        )
    }

    private fun List<DeckCard>.toLocations(): List<CardLocation> =
        groupBy { it.board }
            .toSortedMap()
            .map { (board, entries) ->
                CardLocation(
                    board = board,
                    quantity = entries.sumOf { it.quantity },
                    printings = entries.map { it.printing }.filterNot { it.isUnknown }.distinct(),
                )
            }
}
