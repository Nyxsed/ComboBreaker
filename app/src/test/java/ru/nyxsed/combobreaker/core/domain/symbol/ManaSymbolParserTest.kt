package ru.nyxsed.combobreaker.core.domain.symbol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManaSymbolParserTest {

    private val parser = ManaSymbolParser()

    private fun parse(text: String): List<ManaSegment> {
        val segments = parser.parse(text)
        assertEquals("nothing may be lost or changed", text, segments.joinToString("") { it.source })
        return segments
    }

    /** "text:Add " / "symbol:{G}" / "unknown:{ZZ}". */
    private fun describe(text: String) = parse(text).map {
        when (it) {
            is ManaSegment.Text -> "text:${it.source}"
            is ManaSegment.Symbol -> "symbol:${it.source}"
            is ManaSegment.Unknown -> "unknown:${it.source}"
        }
    }

    @Test
    fun `each required notation is a symbol`() {
        listOf(
            "{G}", "{W}", "{U}", "{B}", "{R}", "{C}", "{T}", "{Q}", "{E}", "{X}", "{10}", "{W/U}", "{2/G}", "{W/P}",
        ).forEach { assertEquals(it, listOf("symbol:$it"), describe(it)) }
    }

    @Test
    fun `several symbols in a row`() {
        assertEquals(listOf("symbol:{2}", "symbol:{G}", "symbol:{G}", "symbol:{T}"), describe("{2}{G}{G}{T}"))
    }

    @Test
    fun `symbols inside sentences keep spaces and punctuation`() {
        assertEquals(
            listOf(
                "text:Add ", "symbol:{G}", "symbol:{G}", "text: to your mana pool. Pay ", "symbol:{2}",
                "symbol:{U}", "text: to activate this ability.",
            ),
            describe("Add {G}{G} to your mana pool. Pay {2}{U} to activate this ability."),
        )
        assertEquals(listOf("text:(", "symbol:{T}", "text:: draw.)"), describe("({T}: draw.)"))
    }

    @Test
    fun `paragraphs and line breaks are kept`() {
        val segments = parse("{T}: Add {G}.\n\nEquip {0}\r\n  indented {W}\n")

        assertTrue(segments.any { it is ManaSegment.Text && "\n\n" in it.source })
        assertEquals(4, segments.count { it is ManaSegment.Symbol })
    }

    @Test
    fun `unknown notations stay as written`() {
        assertEquals(listOf("text:Pay ", "unknown:{UNKNOWN}", "text: now"), describe("Pay {UNKNOWN} now"))
        assertEquals(listOf("unknown:{U/W}"), describe("{U/W}"))
    }

    @Test
    fun `ordinary text is one unchanged part`() {
        val text = "No symbols here: 2 + 2, (W) and [G]."

        assertEquals(listOf(ManaSegment.Text(text)), parse(text))
        assertTrue(parse("").isEmpty())
    }

    @Test
    fun `braces that are not notations are text`() {
        listOf("{}", "{ G }", "{two words}", "{G", "G}", "{" + "a".repeat(41) + "}").forEach {
            assertEquals(it, listOf("text:$it"), describe(it))
        }
        // The inner notation of doubled braces is still found.
        assertEquals(listOf("text:{", "symbol:{G}", "text:}"), describe("{{G}}"))
    }

    @Test
    fun `only notations that could be game symbols are looked up elsewhere`() {
        fun key(text: String) = (parse(text).single() as ManaSegment.Unknown).lookupKey

        assertEquals("{HW}", key("{hw}"))
        assertEquals("{C/P}", key("{C/P}"))
        assertNull(key("{player-name}"))
        assertNull(key("{ABCDEFGH}"))
    }
}
