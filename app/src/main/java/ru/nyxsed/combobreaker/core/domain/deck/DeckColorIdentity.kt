package ru.nyxsed.combobreaker.core.domain.deck

import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.MtgColor

/** The colors of a deck: those of its commanders and main deck. */
object DeckColorIdentity {

    /** The sections that count. */
    val BOARDS = setOf(DeckBoard.COMMANDER, DeckBoard.MAIN)

    /**
     * @return `null` when nothing is known about the cards (e.g. a list imported as text), so that
     * an unknown deck is never shown as colorless.
     */
    fun of(cards: List<DeckCard>): Set<MtgColor>? {
        val counted = cards.filter { it.board in BOARDS }.map { it.card }
        return of(
            colors = counted.flatMapTo(mutableSetOf()) { it.colorIdentity },
            hasCardData = counted.any { it.typeLine != null },
        )
    }

    /** @param hasCardData whether any counted card has more than a name. */
    fun of(colors: Set<MtgColor>, hasCardData: Boolean): Set<MtgColor>? = when {
        colors.isNotEmpty() -> MtgColor.entries.filterTo(linkedSetOf()) { it in colors }
        hasCardData -> emptySet()
        else -> null
    }
}
