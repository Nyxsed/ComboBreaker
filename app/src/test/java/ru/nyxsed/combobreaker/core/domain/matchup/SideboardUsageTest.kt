package ru.nyxsed.combobreaker.core.domain.matchup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.testutil.TestData

class SideboardUsageTest {

    private fun change(
        matchupId: Long,
        cardId: Long,
        quantity: Int,
        order: PlayOrder,
        action: SideboardAction = SideboardAction.IN,
    ) = MatchupSideboardChange(
        id = matchupId * 1000 + cardId * 10 + order.ordinal + action.ordinal * 100,
        matchupId = matchupId,
        card = Card(id = cardId, name = "Card $cardId"),
        action = action,
        quantity = quantity,
        playOrder = order,
    )

    @Test
    fun `the largest quantity of any matchup and play order is the maximum`() {
        val plans = listOf(
            TestData.plan(
                id = 1,
                changes = listOf(
                    change(1, 7, 1, PlayOrder.ON_THE_PLAY),
                    change(1, 7, 2, PlayOrder.ON_THE_DRAW),
                ),
            ),
            TestData.plan(
                id = 2,
                changes = listOf(
                    change(2, 7, 1, PlayOrder.ON_THE_PLAY),
                    change(2, 7, 1, PlayOrder.ON_THE_DRAW),
                ),
            ),
        )

        val usage = plans.sideboardUsage().getValue(7)

        assertEquals(2, usage.maxQuantity)
        assertEquals(listOf(1L, 2L), usage.matchups.map { it.matchupId })
        assertEquals(listOf(1 to 2, 1 to 1), usage.matchups.map { it.onThePlay to it.onTheDraw })
    }

    @Test
    fun `a card taken out or used by no matchup has no usage`() {
        val plans = listOf(
            TestData.plan(id = 1, changes = listOf(change(1, 7, 3, PlayOrder.ON_THE_PLAY, SideboardAction.OUT))),
        )

        val usage = plans.sideboardUsage()

        assertNull(usage[7])
        assertEquals(0, SideboardUsage.Unused.maxQuantity)
        assertFalse(SideboardUsage.Unused.isUsed)
    }

    @Test
    fun `a card brought in for one play order only counts zero for the other`() {
        val plans = listOf(TestData.plan(id = 1, changes = listOf(change(1, 7, 2, PlayOrder.ON_THE_DRAW))))

        val use = plans.sideboardUsage().getValue(7).matchups.single()

        assertEquals(0, use.onThePlay)
        assertEquals(2, use.onTheDraw)
    }
}
