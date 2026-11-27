package ru.nyxsed.combobreaker.core.domain.deck

import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard

/**
 * The main figures of a deck. A figure that cannot be told from the known card data is `null`
 * and is not shown.
 */
data class DeckStats(
    /** Cards of the playing deck: main deck plus commanders. */
    val deckCards: Int,
    val sideboardCards: Int,
    val lands: Int?,
    val creatures: Int?,
    /** Of the playing deck's cards that are not lands. */
    val averageManaValue: Double?,
) {
    companion object {
        fun of(cards: List<DeckCard>): DeckStats {
            val playing = cards.filter { it.board == DeckBoard.MAIN || it.board == DeckBoard.COMMANDER }
            // Types are needed for every card, otherwise a count would be too small.
            val hasAllTypes = playing.isNotEmpty() && playing.all { it.card.typeLine != null }

            fun count(category: CardTypeCategory): Int? = if (hasAllTypes) {
                playing.filter { CardTypeCategory.of(it.card) == category }.sumOf { it.quantity }
            } else {
                null
            }

            val spells = playing.filter { !CardTypeCategory.isLand(it.card) }
            val spellCopies = spells.sumOf { it.quantity }
            val average = if (hasAllTypes && spellCopies > 0 && spells.all { it.card.manaValue != null }) {
                spells.sumOf { checkNotNull(it.card.manaValue) * it.quantity } / spellCopies
            } else {
                null
            }
            return DeckStats(
                deckCards = playing.sumOf { it.quantity },
                sideboardCards = cards.filter { it.board == DeckBoard.SIDEBOARD }.sumOf { it.quantity },
                lands = count(CardTypeCategory.LAND),
                creatures = count(CardTypeCategory.CREATURE),
                averageManaValue = average,
            )
        }
    }
}
