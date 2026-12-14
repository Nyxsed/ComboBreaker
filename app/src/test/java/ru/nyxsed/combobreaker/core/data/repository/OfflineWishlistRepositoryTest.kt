package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import java.time.Instant

/** The wish list kept in the local Room database. */
@RunWith(RobolectricTestRunner::class)
class OfflineWishlistRepositoryTest {

    private lateinit var db: ComboBreakerDatabase
    private lateinit var wishlist: OfflineWishlistRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
        wishlist = OfflineWishlistRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `the list is empty until a card is added, and adding it again gives one more copy`() = runBlocking {
        assertTrue(wishlist.items.first().isEmpty())

        assertTrue(wishlist.add("Opt") is AppResult.Success)
        assertEquals(listOf(WishlistItem("Opt", 1)), wishlist.items.first())

        wishlist.add("Opt")
        assertEquals(listOf(WishlistItem("Opt", 2)), wishlist.items.first())
    }

    @Test
    fun `the cards keep the order they were added in`() = runBlocking {
        wishlist.add("Opt")
        wishlist.add("Shock")
        wishlist.add("Opt")

        assertEquals(listOf("Opt", "Shock"), wishlist.items.first().map { it.name })
    }

    @Test
    fun `the number of copies can be set, and zero removes the card`() = runBlocking {
        wishlist.add("Opt")
        wishlist.add("Shock")

        wishlist.setQuantity("Opt", 4)
        assertEquals(4, wishlist.items.first().first { it.name == "Opt" }.quantity)

        wishlist.setQuantity("Opt", 0)
        assertEquals(listOf(WishlistItem("Shock", 1)), wishlist.items.first())
    }

    @Test
    fun `the list survives a new repository on the same database`() = runBlocking {
        wishlist.add("Opt")

        assertEquals(listOf(WishlistItem("Opt", 1)), OfflineWishlistRepository(db).items.first())
    }

    @Test
    fun `the whole list can be replaced, keeping the printings and the order`() = runBlocking {
        wishlist.add("Opt")
        val replacement = listOf(WishlistItem("Shock", 2, "(M21) 159"), WishlistItem("Opt", 1))

        assertTrue(wishlist.replaceAll(replacement) is AppResult.Success)

        assertEquals(replacement, wishlist.items.first())
    }

    @Test
    fun `a card name is matched without regard to case`() = runBlocking {
        wishlist.add("Opt")
        wishlist.add("opt")

        assertEquals(listOf(WishlistItem("Opt", 2)), wishlist.items.first())
    }

    @Test
    fun `a source refresh keeps manual cards and replaces the cards of the old source`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            name = "Wish list",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.add("Manual")
        wishlist.applySource(source, listOf(WishlistItem("Opt", 2, "(M21) 159", manual = false)))

        assertEquals(listOf("Manual", "Opt"), wishlist.items.first().map { it.name })
        assertEquals("abc", wishlist.source.first()?.publicId)

        wishlist.applySource(
            source.copy(lastSyncedAt = Instant.ofEpochMilli(20)),
            listOf(
                WishlistItem("Opt", 4, "(M21) 159", manual = false),
                WishlistItem("Shock", 1, manual = false),
            ),
        )

        val items = wishlist.items.first()
        assertEquals(listOf("Manual", "Opt", "Shock"), items.map { it.name })
        assertEquals(4, items.first { it.name == "Opt" }.quantity)
        assertTrue(items.first { it.name == "Manual" }.manual)
    }

    @Test
    fun `a manual card is adopted once the source has the same number of copies`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.add("Opt")
        wishlist.applySource(source, listOf(WishlistItem("Opt", 1, manual = false)))

        val item = wishlist.items.first().single()
        assertEquals("Opt", item.name)
        assertEquals(1, item.quantity)
        assertTrue(!item.manual)
    }

    @Test
    fun `a manual card with a different number of copies stays manual`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.add("Opt")
        wishlist.setQuantity("Opt", 4)
        wishlist.applySource(source, listOf(WishlistItem("Opt", 2, manual = false)))

        val item = wishlist.items.first().single()
        assertEquals(4, item.quantity)
        assertTrue(item.manual)
    }

    @Test
    fun `unlinking keeps every card and turns them into manual ones`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.applySource(source, listOf(WishlistItem("Opt", 2, manual = false)))

        assertTrue(wishlist.unlinkSource() is AppResult.Success)

        assertEquals(null, wishlist.source.first())
        assertEquals(listOf(WishlistItem("Opt", 2)), wishlist.items.first())
    }
}
