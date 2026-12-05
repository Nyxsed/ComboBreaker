package ru.nyxsed.combobreaker.core.domain.price

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.PriceGroup
import ru.nyxsed.combobreaker.core.model.PriceSection

/** How far the sellers' mean prices go across the printings of a card. */
class CardPriceRangesTest {

    private val m20 = CardSet("m20", "Core Set 2020")
    private val znr = CardSet("znr", "Zendikar Rising")

    private fun group(set: CardSet?, isFoil: Boolean, average: Int) = PriceGroup(
        set = set,
        isFoil = isFoil,
        count = 1,
        min = average,
        max = average,
        average = average,
    )

    @Test
    fun `each finish gets the range of its mean prices`() {
        val section = PriceSection(
            groups = listOf(
                group(m20, isFoil = false, average = 300),
                group(znr, isFoil = false, average = 150),
                group(m20, isFoil = true, average = 900),
                group(znr, isFoil = true, average = 500),
            ),
            listings = 4,
        )

        val ranges = section.priceRanges()!!

        assertEquals(PriceRange(min = 150, max = 300), ranges.nonfoil)
        assertEquals(PriceRange(min = 500, max = 900), ranges.foil)
    }

    @Test
    fun `a finish the card has no positions for has no range`() {
        val ranges = PriceSection(listOf(group(m20, isFoil = true, average = 900)), listings = 1).priceRanges()!!

        assertNull(ranges.nonfoil)
        assertEquals(PriceRange(min = 900, max = 900), ranges.foil)
    }

    @Test
    fun `a section without positions has no ranges to show`() {
        assertNull(PriceSection(groups = emptyList(), listings = 0).priceRanges())
    }
}
