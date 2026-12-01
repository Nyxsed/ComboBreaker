package ru.nyxsed.combobreaker.core.domain.deck

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat

/** A card whose number of copies differs between the saved deck and a new version of it. */
data class CardChange(
    val cardName: String,
    val board: DeckBoard,
    /** Copies in the saved deck; 0 for a card the new version adds. */
    val before: Int,
    /** Copies in the new version; 0 for a card it removes. */
    val after: Int,
)

/** What an update would change in a saved deck. Notes, matchups and plans are never part of it. */
data class DeckDiff(
    val added: List<CardChange> = emptyList(),
    val removed: List<CardChange> = emptyList(),
    val changed: List<CardChange> = emptyList(),
    val renamedTo: String? = null,
    val newFormat: DeckFormat? = null,
) {
    val cardChangeCount: Int get() = added.size + removed.size + changed.size
    val isEmpty: Boolean get() = cardChangeCount == 0 && renamedTo == null && newFormat == null
}

/** Compares a saved deck with the content an import brings, section by section. Pure function. */
object DeckDiffer {

    fun compare(deck: Deck, current: List<DeckCard>, incoming: DeckContent): DeckDiff {
        val boards = incoming.replacedBoards
        val before = current.filter { it.board in boards }.toQuantities { it.card.name to it.quantity to it.board }
        val after = incoming.cards.filter { it.board in boards }
            .toQuantities { it.cardName to it.quantity to it.board }

        val changes = (before.keys + after.keys).map { key ->
            val old = before[key]
            val new = after[key]
            CardChange(
                cardName = (new ?: old)!!.name,
                board = key.second,
                before = old?.quantity ?: 0,
                after = new?.quantity ?: 0,
            )
        }.filter { it.before != it.after }
            .sortedWith(compareBy<CardChange> { it.board.ordinal }.thenBy { it.cardName.lowercase() })

        return DeckDiff(
            added = changes.filter { it.before == 0 },
            removed = changes.filter { it.after == 0 },
            changed = changes.filter { it.before > 0 && it.after > 0 },
            renamedTo = incoming.name?.trim()?.takeIf { it.isNotEmpty() && it != deck.name },
            newFormat = incoming.format?.takeIf { it != deck.format },
        )
    }

    private data class Entry(val name: String, val quantity: Int)

    /** Entries by (card, section); a card is the same whether its name has one face or both. */
    private inline fun <T> List<T>.toQuantities(entry: (T) -> Pair<Pair<String, Int>, DeckBoard>): Map<Pair<String, DeckBoard>, Entry> {
        val result = linkedMapOf<Pair<String, DeckBoard>, Entry>()
        forEach { item ->
            val (nameAndQuantity, board) = entry(item)
            val key = CardNames.identityKey(nameAndQuantity.first) to board
            val previous = result[key]
            result[key] = Entry(previous?.name ?: nameAndQuantity.first, (previous?.quantity ?: 0) + nameAndQuantity.second)
        }
        return result
    }
}
