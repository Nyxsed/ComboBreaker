package ru.nyxsed.combobreaker.feature.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.integration.PrintingRef

/** The text of a photo, as the device reads it. */
class PhotoTextParserTest {

    private fun line(text: String, x: Float, y: Float, height: Float = 20f, angle: Float = 0f) =
        TextLine(text, x, y, height, angle)

    /** A card seen close enough: the title, the type line, the rules text and the set line. */
    private val singleCard = listOf(
        line("Sol Ring", 100f, 100f),
        line("Artifact", 100f, 200f, height = 14f),
        line("T: Add CC.", 100f, 300f, height = 14f),
        line("CMM EN", 100f, 500f, height = 8f),
        line("400", 100f, 492f, height = 8f),
    )

    @Test
    fun `a title is read, the type line and the rules text are not`() {
        val titles = PhotoTextParser.titles(singleCard)

        assertEquals(listOf("Sol Ring"), titles.map { it.names.first() })
    }

    @Test
    fun `a title is asked for as read and without the mana cost read beside it`() {
        val titles = PhotoTextParser.titles(listOf(line("Sol Ring 1", 100f, 100f)))

        assertEquals(listOf("Sol Ring 1", "Sol Ring"), titles.single().names)
    }

    @Test
    fun `a card whose name is a kind of card is still a title`() {
        val titles = PhotoTextParser.titles(listOf(line("Land Grant", 100f, 100f)))

        assertEquals(listOf("Land Grant"), titles.map { it.names.first() })
    }

    @Test
    fun `a title in the same paragraph as other text is not a card title`() {
        val titles = PhotoTextParser.titles(
            listOf(
                line("Halfling Peasant)", 100f, 100f, height = 12f),
                line("Creature", 100f, 114f, height = 12f),
            ),
        )

        assertTrue(titles.isEmpty())
    }

    @Test
    fun `the set code and the number above it make a printing`() {
        val printing = PhotoTextParser.printings(singleCard).single()

        assertEquals(PrintingRef("CMM", "400"), printing.ref)
    }

    @Test
    fun `the set line may be read together with the artist name, a leading O is a zero`() {
        val lines = listOf(
            line("087/254 U", 100f, 492f, height = 8f),
            line("EMA EN NLS HAMM", 100f, 500f, height = 10f),
        )

        assertEquals(PrintingRef("EMA", "87"), PhotoTextParser.printings(lines).single().ref)
    }

    @Test
    fun `a deck list line keeps its quantity and loses the set in brackets`() {
        val titles = PhotoTextParser.titles(
            listOf(
                line("4 Lightning Bolt", 100f, 100f),
                line("2x Counterspell (CMM) 400", 100f, 140f),
            ),
        )

        assertEquals(listOf(4 to "Lightning Bolt", 2 to "Counterspell"), titles.map { it.listQuantity to it.names.first() })
    }

    @Test
    fun `the set line of a card found by its title is not used for another card`() {
        val lines = singleCard
        val printings = PhotoTextParser.printings(lines)
        val title = PhotoTextParser.titles(lines).single().line

        assertTrue(PhotoTextParser.withoutTitle(printings, listOf(title)).isEmpty())
    }
}
