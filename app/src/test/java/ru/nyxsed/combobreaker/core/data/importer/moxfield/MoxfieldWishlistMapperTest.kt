package ru.nyxsed.combobreaker.core.data.importer.moxfield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldBoardDto
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldBoardEntryDto
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldCardDto
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldDeckDto
import java.time.Instant

class MoxfieldWishlistMapperTest {

    private val syncedAt = Instant.parse("2026-01-02T03:04:05Z")

    @Test
    fun `mainboard becomes the wish list with quantities and printings`() {
        val dto = deck(
            format = "wishList",
            cards = mapOf(
                "a" to entry("Sol Ring", 1, set = "cmm", cn = "400", finish = "nonFoil"),
                "b" to entry("Sol Ring", 2, set = "c21", cn = "263", finish = "foil"),
                "c" to entry("Arcane Signet", 1, set = "eld", cn = "331"),
            ),
        )

        val wishlist = MoxfieldWishlistMapper.map(dto, syncedAt)

        assertEquals("public-1", wishlist.source.publicId)
        assertEquals("https://moxfield.com/decks/public-1", wishlist.source.url)
        assertEquals("My wish list", wishlist.source.name)
        assertEquals(syncedAt, wishlist.source.lastSyncedAt)
        assertEquals(2, wishlist.items.size)
        assertEquals("Sol Ring", wishlist.items[0].name)
        assertEquals(3, wishlist.items[0].quantity)
        assertEquals("(CMM) 400", wishlist.items[0].printing)
        assertFalse(wishlist.items[0].manual)
        assertEquals("Arcane Signet", wishlist.items[1].name)
        assertEquals(1, wishlist.items[1].quantity)
    }

    @Test
    fun `a normal deck is not a wish list`() {
        val dto = deck(format = "commander", cards = mapOf("a" to entry("Sol Ring", 1)))

        val error = runCatching { MoxfieldWishlistMapper.map(dto, syncedAt) }.exceptionOrNull()

        assertEquals(AppException(AppError.NotAWishlist).message, error?.message)
        assertEquals(AppError.NotAWishlist, (error as AppException).error)
    }

    @Test
    fun `an empty mainboard is a valid empty wish list`() {
        val dto = deck(format = "wishList", cards = emptyMap())

        val wishlist = MoxfieldWishlistMapper.map(dto, syncedAt)

        assertEquals(emptyList<Any>(), wishlist.items)
    }

    @Test
    fun `a card without a printing keeps the name only`() {
        val dto = deck(
            format = "wishList",
            cards = mapOf("a" to entry("Opt", 1, set = null, cn = null)),
        )

        val item = MoxfieldWishlistMapper.map(dto, syncedAt).items.single()

        assertEquals("Opt", item.name)
        assertNull(item.printing)
    }

    private fun deck(format: String, cards: Map<String, MoxfieldBoardEntryDto>) = MoxfieldDeckDto(
        publicId = "public-1",
        name = "My wish list",
        format = format,
        publicUrl = "https://moxfield.com/decks/public-1",
        lastUpdatedAtUtc = "2026-01-01T00:00:00Z",
        boards = mapOf("mainboard" to MoxfieldBoardDto(cards = cards)),
    )

    private fun entry(
        name: String,
        quantity: Int,
        set: String? = null,
        cn: String? = null,
        finish: String? = null,
    ) = MoxfieldBoardEntryDto(
        quantity = quantity,
        finish = finish,
        card = MoxfieldCardDto(name = name, set = set, cn = cn),
    )
}
