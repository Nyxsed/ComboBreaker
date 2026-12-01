package ru.nyxsed.combobreaker.core.domain.deck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.testutil.TestData

/** What an update would change in a saved deck. */
class DeckDifferTest {

    private val deck = TestData.deck(1, "Burn", DeckFormat.MODERN)

    private fun content(
        vararg cards: ImportedDeckCard,
        boards: Set<DeckBoard> = DeckBoard.entries.toSet(),
        name: String? = null,
        format: DeckFormat? = null,
    ) = DeckContent(name, format, null, DeckSource.Manual, cards.toList(), boards)

    private fun card(name: String, quantity: Int, board: DeckBoard = DeckBoard.MAIN) = ImportedDeckCard(name, quantity, board)

    @Test
    fun `the same deck has no differences`() {
        val current = listOf(TestData.deckCard(1, "Opt", 4, DeckBoard.MAIN))

        assertTrue(DeckDiffer.compare(deck, current, content(card("opt", 4))).isEmpty)
    }

    @Test
    fun `added, removed and changed cards are told apart`() {
        val current = listOf(
            TestData.deckCard(1, "Opt", 4, DeckBoard.MAIN),
            TestData.deckCard(2, "Island", 20, DeckBoard.MAIN),
            TestData.deckCard(3, "Duress", 2, DeckBoard.SIDEBOARD),
        )

        val diff = DeckDiffer.compare(deck, current, content(card("Opt", 3), card("Island", 20), card("Shock", 4), card("Pyroblast", 1, DeckBoard.SIDEBOARD)))

        assertEquals(listOf("Shock" to 4, "Pyroblast" to 1), diff.added.map { it.cardName to it.after })
        assertEquals(listOf("Duress" to 2), diff.removed.map { it.cardName to it.before })
        assertEquals(listOf(Triple("Opt", 4, 3)), diff.changed.map { Triple(it.cardName, it.before, it.after) })
        assertEquals(4, diff.cardChangeCount)
    }

    @Test
    fun `a card moved between sections is a removal and an addition`() {
        val current = listOf(TestData.deckCard(1, "Duress", 2, DeckBoard.MAIN))

        val diff = DeckDiffer.compare(deck, current, content(card("Duress", 2, DeckBoard.SIDEBOARD)))

        assertEquals(listOf(DeckBoard.SIDEBOARD), diff.added.map { it.board })
        assertEquals(listOf(DeckBoard.MAIN), diff.removed.map { it.board })
    }

    @Test
    fun `sections the source does not provide are not compared`() {
        val current = listOf(
            TestData.deckCard(1, "Opt", 4, DeckBoard.MAIN),
            TestData.deckCard(2, "Duress", 2, DeckBoard.SIDEBOARD),
        )

        val diff = DeckDiffer.compare(deck, current, content(card("Opt", 4), boards = setOf(DeckBoard.MAIN)))

        assertTrue(diff.isEmpty)
    }

    @Test
    fun `a two faced card is the same card under either name`() {
        val current = listOf(TestData.deckCard(1, "Fire // Ice", 1, DeckBoard.MAIN))

        assertTrue(DeckDiffer.compare(deck, current, content(card("Fire", 1))).isEmpty)
    }

    @Test
    fun `a new name and a new format are part of the difference`() {
        val diff = DeckDiffer.compare(deck, emptyList(), content(name = "Burn v2", format = DeckFormat.PIONEER))

        assertEquals("Burn v2", diff.renamedTo)
        assertEquals(DeckFormat.PIONEER, diff.newFormat)
        assertEquals(false, diff.isEmpty)
        assertNull(DeckDiffer.compare(deck, emptyList(), content(name = "Burn")).renamedTo)
    }
}
