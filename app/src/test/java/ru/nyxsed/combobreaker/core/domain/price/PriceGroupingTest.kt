package ru.nyxsed.combobreaker.core.domain.price

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.PriceGroup
import ru.nyxsed.combobreaker.core.model.PriceListing

class PriceGroupingTest {

    private val m20 = CardSet("m20", "Core Set 2020")
    private val slc = CardSet("slc", "Secret Lair Countdown")
    private val classifier = ListingClassifier(listOf(m20, slc))

    private fun listing(rubles: Int, text: String) = PriceListing(rubles, text)

    @Test
    fun `positions of one set and finish give the lowest the highest and the mean price`() {
        val section = groupPrices(
            listOf(listing(1000, "m20 NM"), listing(1500, "M20 SP ru"), listing(3000, "ru m20")),
            classifier,
        )

        assertEquals(
            listOf(PriceGroup(m20, isFoil = false, count = 3, min = 1000, max = 3000, average = 1833)),
            section.groups,
        )
        assertEquals(3, section.listings)
    }

    @Test
    fun `the same set is two groups when one of them is foil`() {
        val groups = groupPrices(
            listOf(listing(1200, "m20"), listing(3400, "m20 foil"), listing(2000, "m20 FOIL"), listing(1400, "m20")),
            classifier,
        ).groups

        assertEquals(
            listOf(
                PriceGroup(m20, isFoil = false, count = 2, min = 1200, max = 1400, average = 1300),
                PriceGroup(m20, isFoil = true, count = 2, min = 2000, max = 3400, average = 2700),
            ),
            groups,
        )
    }

    @Test
    fun `positions without a set make a group of their own`() {
        val groups = groupPrices(listOf(listing(1250, "RUS"), listing(2500, "slc"), listing(1920, "рус")), classifier).groups

        assertEquals(
            listOf(
                PriceGroup(null, isFoil = false, count = 2, min = 1250, max = 1920, average = 1585),
                PriceGroup(slc, isFoil = false, count = 1, min = 2500, max = 2500, average = 2500),
            ),
            groups,
        )
    }

    @Test
    fun `the mean is rounded to a whole ruble`() {
        assertEquals(2, groupPrices(listOf(listing(1, "m20"), listing(2, "m20")), classifier).groups.single().average)
        assertEquals(3, groupPrices(listOf(listing(2, "m20"), listing(3, "m20"), listing(5, "m20")), classifier).groups.single().average)
    }

    @Test
    fun `groups go from the lowest mean price to the highest`() {
        val groups = groupPrices(
            listOf(listing(900, "slc"), listing(1500, "m20 foil"), listing(700, "m20"), listing(800, "m20")),
            classifier,
        ).groups

        assertEquals(listOf(m20 to false, slc to false, m20 to true), groups.map { it.set to it.isFoil })
    }

    @Test
    fun `a group links to its cheapest position`() {
        val group = groupPrices(
            listOf(PriceListing(900, "m20", "https://shop.test/dear"), PriceListing(500, "m20", "https://shop.test/cheap")),
            classifier,
        ).groups.single()

        assertEquals("https://shop.test/cheap", group.cheapestUrl)
    }

    @Test
    fun `positions without a positive price are ignored`() {
        val section = groupPrices(listOf(listing(0, "m20"), listing(-5, "m20"), listing(100, "m20")), classifier)

        assertEquals(1, section.listings)
        assertEquals(100, section.groups.single().min)
    }

    @Test
    fun `nothing gives no groups and keeps the incomplete mark`() {
        val section = groupPrices(emptyList(), classifier, isIncomplete = true)

        assertTrue(section.groups.isEmpty())
        assertEquals(0, section.listings)
        assertTrue(section.isIncomplete)
    }
}
