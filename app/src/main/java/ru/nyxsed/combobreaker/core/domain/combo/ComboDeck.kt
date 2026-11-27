package ru.nyxsed.combobreaker.core.domain.combo

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.integration.ComboQuery
import ru.nyxsed.combobreaker.core.domain.integration.ComboQueryCard
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MissingCard
import ru.nyxsed.combobreaker.core.model.MissingPieces
import java.security.MessageDigest

/** Rules about which part of a deck is searched for combos. Pure functions. */
object ComboDeck {

    /** Sections that form the main part of the searched deck. */
    private val MAIN_BOARDS = setOf(DeckBoard.MAIN, DeckBoard.SIGNATURE_SPELLS)

    /**
     * Commanders and the main deck with their quantities. Sideboard, maybeboard, companion, tokens
     * and supplementary decks are left out. Cards are sorted, so equal decks give equal queries.
     */
    fun query(cards: List<DeckCard>): ComboQuery = ComboQuery(
        commanders = cards.filter { it.board == DeckBoard.COMMANDER }.toQueryCards(),
        main = cards.filter { it.board in MAIN_BOARDS }.toQueryCards(),
    )

    private fun List<DeckCard>.toQueryCards(): List<ComboQueryCard> =
        groupBy { it.card.name }
            .map { (name, entries) -> ComboQueryCard(name, entries.sumOf { it.quantity }) }
            .sortedBy { it.name }

    /**
     * Version of the searched composition: it changes exactly when the cards, quantities or
     * commanders sent to the database change. Notes or sideboard edits keep cached results valid.
     */
    fun fingerprint(query: ComboQuery): String {
        fun List<ComboQueryCard>.canonical() =
            map { "${CardNames.normalize(it.name)}\t${it.quantity}" }.sorted().joinToString("\n")

        val text = "commanders\n${query.commanders.canonical()}\nmain\n${query.main.canonical()}"
        return MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    /**
     * What the searched deck lacks for a combo. The database reports only the category, so the
     * missing piece is worked out from the cards: with no specific card missing, it must be one of
     * the combo's "any card of a kind" requirements.
     */
    fun missingPieces(category: ComboCategory, combo: Combo, query: ComboQuery): MissingPieces {
        if (category.hasAllPieces) return MissingPieces()
        val owned = (query.commanders + query.main)
            .groupBy { CardNames.normalize(it.name) }
            .mapValues { (_, cards) -> cards.sumOf { it.quantity } }
        val missingCards = combo.cards.mapNotNull { card ->
            val short = card.quantity - (owned[CardNames.normalize(card.name)] ?: 0)
            if (short > 0) MissingCard(card.name, short) else null
        }
        return if (missingCards.isNotEmpty()) {
            MissingPieces(cards = missingCards)
        } else {
            MissingPieces(templates = combo.templates.map { it.name })
        }
    }

    private val COMMANDER_FORMATS = setOf(
        DeckFormat.COMMANDER,
        DeckFormat.PAUPER_COMMANDER,
        DeckFormat.DUEL_COMMANDER,
        DeckFormat.PREDH,
    )

    /**
     * Combo databases such as Commander Spellbook are built for Commander (EDH) and its variants.
     * For other formats the search is offered only with an explicit warning.
     */
    fun isCommanderFormat(format: DeckFormat): Boolean = format in COMMANDER_FORMATS
}
