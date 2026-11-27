package ru.nyxsed.combobreaker.core.domain.combo

import ru.nyxsed.combobreaker.core.domain.card.CardIdentity
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.DeckCard

/** Local filtering of already loaded combo results. Pure functions: nothing is requested. */
object ComboFilter {

    /**
     * Combos the deck has in full, as it is: only [ComboCategory.INCLUDED]. Combos missing a
     * card or color, and combos that need another commander, are not complete.
     */
    fun complete(matches: List<ComboMatch>): List<ComboMatch> =
        matches.filter { it.category == ComboCategory.INCLUDED }

    /**
     * Combos that use a card whose name contains [query]: any part of the name, ignoring case
     * (also accents, apostrophe style and extra spaces). A blank query keeps everything.
     */
    fun withCard(matches: List<ComboMatch>, query: String): List<ComboMatch> {
        val wanted = CardNames.normalize(query)
        if (wanted.isEmpty()) return matches
        return matches.filter { match -> match.combo.cards.any { wanted in CardNames.normalize(it.name) } }
    }

    /**
     * The deck's entry of a combo card, or `null` if the deck does not list the card. The card is
     * identified like everywhere else (Oracle ID when both know it, else the name), and the
     * deck's own entry tells which printing the user has.
     */
    fun findInDeck(card: ComboCard, deckCards: List<DeckCard>): DeckCard? {
        val identity = CardIdentity(card.oracleId, sourceKey = null, nameKeys = CardNames.matchKeys(card.name))
        return deckCards.filter { identity.isSameCard(CardIdentity.of(it.card)) }.minByOrNull { it.board.ordinal }
    }
}
