package ru.nyxsed.combobreaker.core.domain.matchup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.testutil.TestData

class SideboardSummaryTest {

    private fun change(
        matchupId: Long,
        cardId: Long,
        name: String,
        action: SideboardAction,
        quantity: Int,
        order: PlayOrder = PlayOrder.ON_THE_PLAY,
    ) = TestData.change(cardId, name, action, quantity, matchupId = matchupId).copy(playOrder = order)

    @Test
    fun `cards are counted once per matchup in either play order`() {
        val cards = listOf(
            TestData.deckCard(1, "Lightning Bolt", 4, DeckBoard.MAIN),
            TestData.deckCard(7, "Pyroblast", 3, DeckBoard.SIDEBOARD),
            TestData.deckCard(8, "Hydroblast", 2, DeckBoard.SIDEBOARD),
            TestData.deckCard(9, "Red Elemental Blast", 1, DeckBoard.SIDEBOARD),
        )
        val plans = listOf(
            TestData.plan(
                id = 1,
                changes = listOf(
                    change(1, 7, "Pyroblast", SideboardAction.IN, 2, PlayOrder.ON_THE_PLAY),
                    change(1, 7, "Pyroblast", SideboardAction.IN, 1, PlayOrder.ON_THE_DRAW),
                    change(1, 8, "Hydroblast", SideboardAction.IN, 1),
                    change(1, 1, "Lightning Bolt", SideboardAction.OUT, 2),
                ),
            ),
            TestData.plan(
                id = 2,
                changes = listOf(
                    change(2, 7, "Pyroblast", SideboardAction.IN, 1, PlayOrder.ON_THE_DRAW),
                    change(2, 1, "Lightning Bolt", SideboardAction.OUT, 1),
                ),
            ),
            TestData.plan(
                id = 3,
                changes = listOf(
                    change(3, 7, "Pyroblast", SideboardAction.IN, 1),
                    change(3, 9, "Red Elemental Blast", SideboardAction.IN, 0),
                    change(3, 1, "Lightning Bolt", SideboardAction.OUT, 1, PlayOrder.ON_THE_DRAW),
                ),
            ),
        )

        val summary = summarizeSideboard(cards, plans)

        assertEquals(listOf("Pyroblast" to 3, "Hydroblast" to 1), summary.broughtIn.map { it.name to it.matchupCount })
        assertEquals(listOf("Lightning Bolt" to 3), summary.takenOut.map { it.name to it.matchupCount })
        assertEquals(listOf("Red Elemental Blast" to 0), summary.unused.map { it.name to it.matchupCount })
        assertTrue(summary.hasSideboard)
        assertTrue(summary.hasPlans)
    }

    @Test
    fun `only current main deck cards are ranked when taken out`() {
        val cards = listOf(
            TestData.deckCard(1, "Lightning Bolt", 4, DeckBoard.MAIN),
            TestData.deckCard(2, "Lava Spike", 4, DeckBoard.MAIN),
            TestData.deckCard(3, "Mountain", 20, DeckBoard.MAIN),
            TestData.deckCard(4, "Ragavan", 1, DeckBoard.COMMANDER),
            TestData.deckCard(7, "Pyroblast", 2, DeckBoard.SIDEBOARD),
        )
        val plans = listOf(
            TestData.plan(
                id = 1,
                changes = listOf(
                    change(1, 2, "Lava Spike", SideboardAction.OUT, 2, PlayOrder.ON_THE_PLAY),
                    change(1, 2, "Lava Spike", SideboardAction.OUT, 2, PlayOrder.ON_THE_DRAW),
                    change(1, 1, "Lightning Bolt", SideboardAction.OUT, 1),
                    change(1, 99, "Card no longer in the deck", SideboardAction.OUT, 1),
                    change(1, 4, "Ragavan", SideboardAction.OUT, 1),
                    change(1, 7, "Pyroblast", SideboardAction.IN, 1),
                ),
            ),
            TestData.plan(
                id = 2,
                changes = listOf(
                    change(2, 2, "Lava Spike", SideboardAction.OUT, 1),
                    change(2, 1, "Lightning Bolt", SideboardAction.OUT, 1),
                ),
            ),
            TestData.plan(
                id = 3,
                changes = listOf(
                    change(3, 2, "Lava Spike", SideboardAction.OUT, 1, PlayOrder.ON_THE_DRAW),
                    change(3, 3, "Mountain", SideboardAction.OUT, 1),
                ),
            ),
        )

        val summary = summarizeSideboard(cards, plans)

        assertEquals(
            listOf("Lava Spike" to 3, "Lightning Bolt" to 2, "Mountain" to 1),
            summary.takenOut.map { it.name to it.matchupCount },
        )
        assertEquals(listOf("Pyroblast" to 1), summary.broughtIn.map { it.name to it.matchupCount })
        assertTrue(summary.unused.isEmpty())
    }

    @Test
    fun `equal counts are sorted by name and unused sideboard cards too`() {
        val cards = listOf(
            TestData.deckCard(12, "Zephyr", 1, DeckBoard.SIDEBOARD),
            TestData.deckCard(11, "Alpha", 1, DeckBoard.SIDEBOARD),
            TestData.deckCard(10, "Beta", 1, DeckBoard.SIDEBOARD),
            TestData.deckCard(13, "Gamma", 1, DeckBoard.SIDEBOARD),
        )
        val plans = listOf(
            TestData.plan(
                id = 1,
                changes = listOf(
                    change(1, 12, "Zephyr", SideboardAction.IN, 1),
                    change(1, 11, "Alpha", SideboardAction.IN, 1),
                ),
            ),
            TestData.plan(
                id = 2,
                changes = listOf(
                    change(2, 12, "Zephyr", SideboardAction.IN, 1),
                    change(2, 11, "Alpha", SideboardAction.IN, 1),
                    change(2, 10, "Beta", SideboardAction.IN, 0),
                ),
            ),
        )

        val summary = summarizeSideboard(cards, plans)

        assertEquals(listOf("Alpha" to 2, "Zephyr" to 2), summary.broughtIn.map { it.name to it.matchupCount })
        assertEquals(listOf("Beta" to 0, "Gamma" to 0), summary.unused.map { it.name to it.matchupCount })
    }

    @Test
    fun `no plans leaves the sideboard unused and is not reported as changes`() {
        val cards = listOf(
            TestData.deckCard(1, "Lightning Bolt", 4, DeckBoard.MAIN),
            TestData.deckCard(7, "Pyroblast", 2, DeckBoard.SIDEBOARD),
        )

        val summary = summarizeSideboard(cards, emptyList())

        assertTrue(summary.broughtIn.isEmpty())
        assertTrue(summary.takenOut.isEmpty())
        assertEquals(listOf("Pyroblast" to 0), summary.unused.map { it.name to it.matchupCount })
        assertTrue(summary.hasSideboard)
        assertFalse(summary.hasPlans)
    }

    @Test
    fun `an empty deck and plans give the empty summary`() {
        assertEquals(SideboardSummary.Empty, summarizeSideboard(emptyList(), emptyList()))
        assertFalse(SideboardSummary.Empty.hasSideboard)
        assertFalse(SideboardSummary.Empty.hasPlans)
    }

    @Test
    fun `a plan that only takes cards out still reports all sideboard cards unused`() {
        val cards = listOf(
            TestData.deckCard(1, "Lightning Bolt", 4, DeckBoard.MAIN),
            TestData.deckCard(7, "Pyroblast", 2, DeckBoard.SIDEBOARD),
        )
        val plans = listOf(
            TestData.plan(
                id = 1,
                changes = listOf(change(1, 1, "Lightning Bolt", SideboardAction.OUT, 2)),
            ),
        )

        val summary = summarizeSideboard(cards, plans)

        assertEquals(listOf("Lightning Bolt" to 1), summary.takenOut.map { it.name to it.matchupCount })
        assertTrue(summary.broughtIn.isEmpty())
        assertEquals(listOf("Pyroblast" to 0), summary.unused.map { it.name to it.matchupCount })
        assertTrue(summary.hasSideboard)
        assertTrue(summary.hasPlans)
    }
}
