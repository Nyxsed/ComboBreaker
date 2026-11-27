package ru.nyxsed.combobreaker.core.domain.symbol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Expected characters are those of the CSS of Mana Font 1.18.0. */
class ManaSymbolMapperTest {

    private val mapper = ManaSymbolMapper()

    private fun circle(glyph: Int, fill: ManaFill) = ManaSymbol.Circle(glyph.toChar(), fill)

    @Test
    fun `the five colors and colorless have their own circles`() {
        assertEquals(circle(0xe600, ManaFill.WHITE), mapper.map("W"))
        assertEquals(circle(0xe601, ManaFill.BLUE), mapper.map("U"))
        assertEquals(circle(0xe602, ManaFill.BLACK), mapper.map("B"))
        assertEquals(circle(0xe603, ManaFill.RED), mapper.map("R"))
        assertEquals(circle(0xe604, ManaFill.GREEN), mapper.map("G"))
        assertEquals(circle(0xe904, ManaFill.GENERIC), mapper.map("C"))
    }

    @Test
    fun `tap, untap, energy, variables and snow`() {
        assertEquals(circle(0xe61a, ManaFill.GENERIC), mapper.map("T"))
        assertEquals(circle(0xe61b, ManaFill.UNTAP), mapper.map("Q"))
        assertEquals(ManaSymbol.Plain(0xe907.toChar()), mapper.map("E"))
        assertEquals(circle(0xe615, ManaFill.GENERIC), mapper.map("X"))
        assertEquals(circle(0xe616, ManaFill.GENERIC), mapper.map("Y"))
        assertEquals(circle(0xe617, ManaFill.GENERIC), mapper.map("Z"))
        assertEquals(ManaSymbol.Snow(0xe619.toChar()), mapper.map("S"))
    }

    @Test
    fun `numbers are generic mana`() {
        assertEquals(circle(0xe605, ManaFill.GENERIC), mapper.map("0"))
        assertEquals(circle(0xe60f, ManaFill.GENERIC), mapper.map("10"))
        (0..20).forEach { assertNotNull("$it", mapper.map("$it")) }
        listOf("100", "1000000", "½", "∞").forEach { assertNotNull(it, mapper.map(it)) }
        assertNull(mapper.map("21"))
    }

    @Test
    fun `hybrid mana has two halves in the order written`() {
        assertEquals(
            ManaSymbol.Split(0xe600.toChar(), ManaFill.HALF_WHITE, 0xe601.toChar(), ManaFill.HALF_BLUE),
            mapper.map("W/U"),
        )
        assertEquals(
            ManaSymbol.Split(0xe607.toChar(), ManaFill.HALF_COLORLESS, 0xe604.toChar(), ManaFill.HALF_GREEN),
            mapper.map("2/G"),
        )
        assertEquals(
            ManaSymbol.Split(0xe904.toChar(), ManaFill.HALF_COLORLESS, 0xe603.toChar(), ManaFill.HALF_RED),
            mapper.map("C/R"),
        )
        // As in the CSS, red comes first in red-white.
        assertEquals(0xe603.toChar(), (mapper.map("R/W") as ManaSymbol.Split).firstGlyph)
    }

    @Test
    fun `phyrexian mana, also hybrid`() {
        assertEquals(circle(0xe618, ManaFill.WHITE), mapper.map("W/P"))
        assertEquals(circle(0xe618, ManaFill.GENERIC), mapper.map("H"))
        assertEquals(
            ManaSymbol.Split(0xe618.toChar(), ManaFill.HALF_GREEN, 0xe618.toChar(), ManaFill.HALF_BLUE),
            mapper.map("G/U/P"),
        )
    }

    @Test
    fun `every symbol of the real Scryfall list is mapped, except the three the font lacks`() {
        // The `symbol` values of GET https://api.scryfall.com/symbology.
        val scryfall = (
            "T Q E P PW CHAOS A TK X Y Z 0 ½ 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 100 1000000 ∞ " +
                "W/U W/B B/R B/G U/B U/R R/G R/W G/W G/U B/G/P B/R/P G/U/P G/W/P R/G/P R/W/P U/B/P U/R/P W/B/P " +
                "W/U/P C/W C/U C/B C/R C/G 2/W 2/U 2/B 2/R 2/G H W/P U/P B/P R/P G/P C/P HW HR W U B R G C S L D"
            ).split(" ")

        assertEquals(84, scryfall.size)
        assertEquals(listOf("C/P", "HW", "HR"), scryfall.filter { mapper.map(it) == null })
    }

    @Test
    fun `notations that differ from the class names`() {
        // {P} is the pawprint; the class "p" of the font is the Phyrexian sign.
        assertEquals(ManaSymbol.Plain(ManaFontGlyphs.byName.getValue("paw")), mapper.map("P"))
        assertEquals(ManaSymbol.Plain(ManaFontGlyphs.byName.getValue("planeswalker")), mapper.map("PW"))
        assertEquals(ManaSymbol.Plain(0xe61d.toChar()), mapper.map("CHAOS"))
        assertNotNull(mapper.map("A"))
        assertNotNull(mapper.map("TK"))
    }

    @Test
    fun `cost symbols ignore the letter case`() {
        assertEquals(mapper.map("G"), mapper.map("g"))
        assertEquals(mapper.map("W/U"), mapper.map("w/u"))
        assertEquals(mapper.map("T"), mapper.map("t"))
        assertEquals(mapper.map("T"), mapper.map("tap"))
        assertEquals(mapper.map("Q"), mapper.map("untap"))
    }

    @Test
    fun `halves are never reordered or glued into another symbol`() {
        listOf("U/W", "G/R", "W/2", "P/W", "1/2", "W/W", "WU", "wu", "gup", "wp", "1/0").forEach {
            assertNull(it, mapper.map(it))
        }
    }

    @Test
    fun `other symbols of the font are available by their full lower case name`() {
        listOf("flashback", "loyalty-up", "loyalty-down", "loyalty-start", "chaos", "ability-flying", "guild-azorius")
            .forEach { assertEquals(it, ManaSymbol.Plain(ManaFontGlyphs.byName.getValue(it)), mapper.map(it)) }
        // Capitalized words and unknown names stay text.
        listOf("Land", "Flashback", "unknown", "UNKNOWN", "ms-g", "").forEach { assertNull(it, mapper.map(it)) }
    }

    @Test
    fun `the generated table has the whole font and the table can be extended`() {
        assertEquals("1.18.0", ManaFontGlyphs.VERSION)
        assertEquals(560, ManaFontGlyphs.byName.size)
        assertTrue(ManaFontGlyphs.byName.values.all { it.code in 0xe000..0xf8ff })

        val extended = ManaSymbolMapper(ManaFontGlyphs.byName + ("new-symbol" to ''))
        assertEquals(ManaSymbol.Plain(''), extended.map("new-symbol"))
    }
}
