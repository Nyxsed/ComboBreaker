package ru.nyxsed.combobreaker.core.domain.combo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard

class ComboFilterTest {

    private fun match(id: String, vararg cards: String, category: ComboCategory = ComboCategory.INCLUDED) =
        ComboMatch(category, Combo(id = id, cards = cards.map { ComboCard(it) }, url = ""))

    private val matches = listOf(
        match("1", "Demonic Consultation", "Thassa's Oracle"),
        match("2", "Sanguine Bond", "Exquisite Blood"),
        match("3", "Lim-Dûl's Vault"),
    )

    private fun search(query: String) = ComboFilter.withCard(matches, query).map { it.combo.id }

    @Test
    fun `only combos the deck has in full are complete`() {
        val all = ComboCategory.entries.map { match(it.name, "A", category = it) }

        assertEquals(listOf("INCLUDED"), ComboFilter.complete(all).map { it.combo.id })
    }

    @Test
    fun `any part of a card name finds the combo, ignoring case, accents and apostrophes`() {
        assertEquals(listOf("1"), search("thassa"))
        assertEquals(listOf("1"), search("CONSULT"))
        assertEquals(listOf("1"), search("  a’s ora "))
        assertEquals(listOf("2"), search("blood"))
        assertEquals(listOf("3"), search("lim-dul"))
    }

    @Test
    fun `a blank query keeps everything and an unknown card finds nothing`() {
        assertEquals(listOf("1", "2", "3"), search(""))
        assertEquals(listOf("1", "2", "3"), search("   "))
        assertTrue(search("Black Lotus").isEmpty())
    }

    @Test
    fun `a combo card is found in the deck by oracle id before the name`() {
        fun deckCard(id: Long, name: String, oracleId: String? = null, board: DeckBoard = DeckBoard.MAIN) =
            DeckCard(Card(id, name, oracleId = oracleId), 1, board)

        val renamed = deckCard(1, "Printed other name", oracleId = "o-1")
        val twin = deckCard(2, "Twin", oracleId = "o-other")
        val byName = deckCard(3, "Plain")
        val deck = listOf(renamed, twin, byName)

        assertEquals(renamed, ComboFilter.findInDeck(ComboCard("Oracle name", oracleId = "o-1"), deck))
        // The same name but another card.
        assertNull(ComboFilter.findInDeck(ComboCard("Twin", oracleId = "o-2"), deck))
        assertEquals(byName, ComboFilter.findInDeck(ComboCard("plain", oracleId = "o-3"), deck))
        assertNull(ComboFilter.findInDeck(ComboCard("Absent"), deck))
    }

    @Test
    fun `the entry of the most prominent section is used`() {
        val card = Card(1, "Fire // Ice")
        val deck = listOf(DeckCard(card, 1, DeckBoard.MAYBEBOARD), DeckCard(card, 1, DeckBoard.MAIN))

        assertEquals(DeckBoard.MAIN, ComboFilter.findInDeck(ComboCard("Fire // Ice"), deck)?.board)
    }
}
