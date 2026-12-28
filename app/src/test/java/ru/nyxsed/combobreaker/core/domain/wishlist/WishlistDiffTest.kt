package ru.nyxsed.combobreaker.core.domain.wishlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.WishlistChange
import ru.nyxsed.combobreaker.core.model.WishlistItem

class WishlistDiffTest {

    @Test
    fun `the same cards with the same copies have no changes`() {
        val changes = WishlistDiff.between(
            items = listOf(WishlistItem("Opt", 2), WishlistItem("Shock", 1)),
            source = listOf(WishlistItem("Opt", 2, manual = false), WishlistItem("Shock", 1, manual = false)),
        )

        assertTrue(changes.isEmpty)
    }

    @Test
    fun `cards added in the app are listed with their copies`() {
        val changes = WishlistDiff.between(
            items = listOf(WishlistItem("Opt", 1), WishlistItem("Sol Ring", 2)),
            source = listOf(WishlistItem("Opt", 1, manual = false)),
        )

        assertEquals(listOf(WishlistChange("Sol Ring", 2)), changes.added)
        assertTrue(changes.removed.isEmpty())
    }

    @Test
    fun `changed copies of a source card are split into added and removed`() {
        val changes = WishlistDiff.between(
            items = listOf(WishlistItem("Opt", 4), WishlistItem("Shock", 1)),
            source = listOf(WishlistItem("Opt", 2, manual = false), WishlistItem("Shock", 3, manual = false)),
        )

        assertEquals(listOf(WishlistChange("Opt", 2)), changes.added)
        assertEquals(listOf(WishlistChange("Shock", 2)), changes.removed)
    }

    @Test
    fun `a source card removed from the app is listed with all its copies`() {
        val changes = WishlistDiff.between(
            items = listOf(WishlistItem("Opt", 2)),
            source = listOf(
                WishlistItem("Opt", 2, manual = false),
                WishlistItem("Shock", 3, manual = false),
            ),
        )

        assertTrue(changes.added.isEmpty())
        assertEquals(listOf(WishlistChange("Shock", 3)), changes.removed)
    }

    @Test
    fun `card names are compared without regard to case`() {
        val changes = WishlistDiff.between(
            items = listOf(WishlistItem("Opt", 2)),
            source = listOf(WishlistItem("opt", 2, manual = false)),
        )

        assertTrue(changes.isEmpty)
    }
}
