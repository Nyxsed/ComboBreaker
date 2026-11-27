package ru.nyxsed.combobreaker.core.domain.deck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.MtgColor

class DeckFiguresTest {

    private fun card(
        id: Long,
        name: String,
        quantity: Int,
        board: DeckBoard = DeckBoard.MAIN,
        type: String? = null,
        manaValue: Double? = null,
        identity: Set<MtgColor> = emptySet(),
    ) = DeckCard(Card(id, name, typeLine = type, manaValue = manaValue, colorIdentity = identity), quantity, board)

    private val cards = listOf(
        card(1, "Elf", 4, type = "Creature — Elf", manaValue = 1.0, identity = setOf(MtgColor.GREEN)),
        card(2, "Giant", 2, type = "Creature — Giant", manaValue = 4.0, identity = setOf(MtgColor.RED)),
        card(3, "Forest", 20, type = "Basic Land — Forest", manaValue = 0.0, identity = setOf(MtgColor.GREEN)),
        card(4, "Blast", 3, DeckBoard.SIDEBOARD, "Instant", 1.0, setOf(MtgColor.BLUE)),
    )

    @Test
    fun `figures count the playing deck and the sideboard apart`() {
        val stats = DeckStats.of(cards)

        assertEquals(26, stats.deckCards)
        assertEquals(3, stats.sideboardCards)
        assertEquals(20, stats.lands)
        assertEquals(6, stats.creatures)
        // Lands do not lower the average: (4 * 1 + 2 * 4) / 6.
        assertEquals(2.0, stats.averageManaValue!!, 1e-9)
    }

    @Test
    fun `figures that cannot be told are not shown`() {
        val unknown = DeckStats.of(cards + card(9, "Mystery", 1))

        assertEquals(27, unknown.deckCards)
        assertNull(unknown.lands)
        assertNull(unknown.creatures)
        assertNull(unknown.averageManaValue)
    }

    @Test
    fun `colors are those of the commanders and main deck, in the usual order`() {
        assertEquals(listOf(MtgColor.RED, MtgColor.GREEN), DeckColorIdentity.of(cards)!!.toList())
    }

    @Test
    fun `a deck of names only has unknown colors, one of artifacts has none`() {
        assertNull(DeckColorIdentity.of(listOf(card(1, "Elf", 4))))
        assertEquals(emptySet<MtgColor>(), DeckColorIdentity.of(listOf(card(1, "Golem", 4, type = "Artifact"))))
    }
}
