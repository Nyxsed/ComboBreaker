package ru.nyxsed.combobreaker.core.domain.wishlist

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.WishlistItem

class WishlistTextTest {

    private val moxfield = """
        1 Abrupt Decay (RTR) 141
        1 Agadeem's Awakening / Agadeem, the Undercrypt (ZNR) 90
        1 An Offer You Can't Refuse (SNC) 51
    """.trimIndent()

    @Test
    fun `a Moxfield list is read and written back unchanged`() {
        val parsed = WishlistText.parse(moxfield)

        assertEquals(emptyList<String>(), parsed.unrecognizedLines)
        assertEquals(WishlistItem("Abrupt Decay", 1, "(RTR) 141"), parsed.items[0])
        assertEquals("Agadeem's Awakening // Agadeem, the Undercrypt", parsed.items[1].name)
        assertEquals(moxfield, WishlistText.format(parsed.items))
    }

    @Test
    fun `the printing is optional and a foil marker stays with it`() {
        val parsed = WishlistText.parse("2x Opt\n\n1 Sol Ring (CMM) 400 *F*")

        assertEquals(
            listOf(WishlistItem("Opt", 2), WishlistItem("Sol Ring", 1, "(CMM) 400 *F*")),
            parsed.items,
        )
    }

    @Test
    fun `a repeated card is one item and unknown lines are reported`() {
        val parsed = WishlistText.parse("1 Opt (XLN) 65\nSideboard\n2 opt (ELD) 59\n0 Shock")

        assertEquals(listOf(WishlistItem("Opt", 3, "(XLN) 65")), parsed.items)
        assertEquals(listOf("Sideboard", "0 Shock"), parsed.unrecognizedLines)
    }
}
