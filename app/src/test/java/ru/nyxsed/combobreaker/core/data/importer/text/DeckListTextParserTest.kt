package ru.nyxsed.combobreaker.core.data.importer.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard

class DeckListTextParserTest {

    private fun ParsedDeckList.summary() = cards.map { Triple(it.cardName, it.quantity, it.board) }

    @Test
    fun `plain list goes to main deck`() {
        val parsed = DeckListTextParser.parse("4 Lightning Bolt\n4x Counterspell\n1 Island")

        assertEquals(
            listOf(
                Triple("Lightning Bolt", 4, DeckBoard.MAIN),
                Triple("Counterspell", 4, DeckBoard.MAIN),
                Triple("Island", 1, DeckBoard.MAIN),
            ),
            parsed.summary(),
        )
        assertTrue(parsed.unrecognizedLines.isEmpty())
    }

    @Test
    fun `arena export with sections, printings and name`() {
        val text = """
            About
            Name Atraxa Superfriends

            Commander
            1 Atraxa, Praetors' Voice (2X2) 190

            Companion
            1 Lurrus of the Dream-Den (IKO) 226

            Deck
            1 Sol Ring (CMM) 400 *F*
            1 Fire // Ice (MH2) 290

            Sideboard
            2 Pyroblast

            Maybeboard
            1 Doubling Season

            Tokens
            1 Spirit
        """.trimIndent()

        val parsed = DeckListTextParser.parse(text)

        assertEquals("Atraxa Superfriends", parsed.name)
        assertEquals(
            listOf(
                Triple("Atraxa, Praetors' Voice", 1, DeckBoard.COMMANDER),
                Triple("Lurrus of the Dream-Den", 1, DeckBoard.COMPANION),
                Triple("Sol Ring", 1, DeckBoard.MAIN),
                Triple("Fire // Ice", 1, DeckBoard.MAIN),
                Triple("Pyroblast", 2, DeckBoard.SIDEBOARD),
                Triple("Spirit", 1, DeckBoard.TOKENS),
            ),
            parsed.summary(),
        )
        assertEquals(CardPrinting(setCode = "CMM", collectorNumber = "400"), parsed.cards[2].printing)
        assertEquals(CardPrinting(setCode = "2X2", collectorNumber = "190"), parsed.cards[0].printing)
    }

    @Test
    fun `cards of a maybeboard are left out and do not fall into another section`() {
        val parsed = DeckListTextParser.parse("4 Ponder\n\nConsidering:\n2 Opt\nSB: 1 Duress\n1 Shock\n")

        assertEquals(
            listOf(Triple("Ponder", 4, DeckBoard.MAIN), Triple("Duress", 1, DeckBoard.SIDEBOARD)),
            parsed.summary(),
        )
        assertEquals(emptyList<String>(), parsed.unrecognizedLines)
    }

    @Test
    fun `mtgo layout uses blank line as sideboard separator`() {
        val parsed = DeckListTextParser.parse("4 Ponder\n4 Brainstorm\n\n3 Flusterstorm\n2 Pyroblast\n")

        assertEquals(
            listOf(DeckBoard.MAIN, DeckBoard.MAIN, DeckBoard.SIDEBOARD, DeckBoard.SIDEBOARD),
            parsed.cards.map { it.board },
        )
    }

    @Test
    fun `blank lines inside explicit sections do not switch to sideboard`() {
        val parsed = DeckListTextParser.parse("Deck\n4 Ponder\n\n4 Brainstorm\nSideboard\n1 Pyroblast")

        assertEquals(listOf(DeckBoard.MAIN, DeckBoard.MAIN, DeckBoard.SIDEBOARD), parsed.cards.map { it.board })
    }

    @Test
    fun `sb prefix and comment headers with counts`() {
        val parsed = DeckListTextParser.parse("// Mainboard (2)\n2 Opt\nSB: 1 Negate\n// Sideboard:\n1 Duress")

        assertEquals(
            listOf(Triple("Opt", 2, DeckBoard.MAIN), Triple("Negate", 1, DeckBoard.SIDEBOARD), Triple("Duress", 1, DeckBoard.SIDEBOARD)),
            parsed.summary(),
        )
    }

    @Test
    fun `garbage lines are reported, not turned into cards`() {
        val parsed = DeckListTextParser.parse("Deck\n4 Opt\nthis is not a card\n0 Island")

        assertEquals(listOf("Opt"), parsed.cards.map { it.cardName })
        assertEquals(listOf("this is not a card", "0 Island"), parsed.unrecognizedLines)
        assertNull(parsed.name)
    }

    @Test
    fun `card name with parentheses that are not a set code is kept`() {
        val parsed = DeckListTextParser.parse("1 Our Market Research Shows That Players Like Really Long Card Names So We Made this Card to Have the Absolute Longest Card Name Ever Elemental")

        assertEquals(1, parsed.cards.size)
        assertEquals(CardPrinting.Unknown, parsed.cards.single().printing)
    }
}
