package ru.nyxsed.combobreaker.core.domain.deck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import kotlin.random.Random

class DeckFaceCardSelectorTest {

    private val selector = DeckFaceCardSelector(Random(1))

    private fun card(
        id: Long,
        name: String,
        quantity: Int,
        board: DeckBoard = DeckBoard.MAIN,
        type: String? = "Creature — Elf",
    ) = DeckCard(Card(id, name, typeLine = type), quantity, board)

    private val forest = card(9, "Forest", 20, type = "Basic Land — Forest")

    @Test
    fun `a commander deck shows its commander, whatever the main deck has`() {
        val cards = listOf(card(1, "Elf", 30), card(2, "Marwyn", 1, DeckBoard.COMMANDER))

        assertEquals(listOf(2L), selector.select(cards))
    }

    @Test
    fun `a pair of commanders gives two face cards in a stable order`() {
        val cards = listOf(
            card(1, "Thrasios", 1, DeckBoard.COMMANDER),
            card(2, "Kraum", 1, DeckBoard.COMMANDER),
            card(3, "Elf", 30),
        )

        assertEquals(listOf(2L, 1L), selector.select(cards))
        assertEquals(listOf(2L, 1L), selector.select(cards.reversed()))
    }

    @Test
    fun `without a commander the non-land card with the most copies is chosen`() {
        val cards = listOf(card(1, "A", 4), card(2, "B", 3), card(3, "Side", 15, DeckBoard.SIDEBOARD), forest)

        assertEquals(listOf(1L), selector.select(cards))
    }

    @Test
    fun `a tie is broken at random and never by a land`() {
        val cards = listOf(card(1, "Card A", 4), card(2, "Card B", 4), card(3, "Card C", 2), forest)

        val chosen = (0 until 100).map { DeckFaceCardSelector(Random(it)).select(cards).single() }.toSet()

        assertEquals(setOf(1L, 2L), chosen)
    }

    @Test
    fun `every kind of land is excluded`() {
        val cards = listOf(
            card(1, "Seat of the Synod", 4, type = "Artifact Land"),
            card(2, "Dryad Arbor", 4, type = "Land Creature — Forest Dryad"),
            card(3, "Ash Barrens", 4, type = "Land"),
            // No type data (text list): basic lands are still known by name.
            card(4, "Snow-Covered Forest", 12, type = null),
            card(5, "Opt", 1, type = "Instant"),
        )

        assertEquals(listOf(5L), selector.select(cards))
    }

    @Test
    fun `a spell with a land on its back is not a land`() {
        val cards = listOf(card(1, "Malakir Rebirth // Malakir Mire", 4, type = "Instant // Land"), forest)

        assertEquals(listOf(1L), selector.select(cards))
    }

    @Test
    fun `a deck with nothing suitable has no face`() {
        assertTrue(selector.select(emptyList()).isEmpty())
        assertTrue(selector.select(listOf(forest, card(1, "Opt", 4, DeckBoard.MAYBEBOARD))).isEmpty())
        assertTrue(selector.select(listOf(card(1, "Opt", 4, DeckBoard.SIDEBOARD))).isEmpty())
    }

    @Test
    fun `a stored face is kept while its card is in the deck, even if the rules would pick another`() {
        val cards = listOf(card(1, "A", 4), card(2, "Chosen before", 1, DeckBoard.SIDEBOARD))

        assertEquals(listOf(2L), selector.select(cards, current = listOf(2L)))
    }

    @Test
    fun `a face that left the deck is chosen again`() {
        val cards = listOf(card(1, "A", 4), card(2, "Removed", 1, DeckBoard.MAYBEBOARD))

        assertEquals(listOf(1L), selector.select(cards, current = listOf(2L)))
        assertEquals(listOf(1L), selector.select(cards, current = listOf(77L)))
    }

    @Test
    fun `a pair is chosen again when one of the two is gone`() {
        val cards = listOf(card(1, "Remaining", 1, DeckBoard.COMMANDER), card(3, "Elf", 4))

        assertEquals(listOf(1L), selector.select(cards, current = listOf(1L, 2L)))
    }
}
