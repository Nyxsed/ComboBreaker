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
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.price.PriceRange
import ru.nyxsed.combobreaker.core.model.WishlistChange
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import ru.nyxsed.combobreaker.testutil.TestData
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
    fun `a stale attempt cannot modify a replacement list or restore a removed link`() = runBlocking {
        val original = WishlistSource("a", "https://moxfield.com/decks/a", lastSyncedAt = Instant.EPOCH)
        val replacement = original.copy(publicId = "b", url = "https://moxfield.com/decks/b")
        val at = Instant.ofEpochMilli(1234)
        val expected = original.copy(lastAttemptAt = at)
        val remote = listOf(WishlistItem("Opt", 1, manual = false))
        wishlist.applySource(original, emptyList())
        assertEquals(AppResult.Success(true), wishlist.markSourceAttempt(at, original))
        wishlist.applySource(expected, remote, expected)
        assertEquals(remote, wishlist.items.first())

        wishlist.applySource(replacement, emptyList())
        assertEquals(AppResult.Success(false), wishlist.markSourceAttempt(at, original))
        wishlist.applySource(expected, remote, expected)
        assertEquals(replacement, wishlist.source.first())
        assertTrue(wishlist.items.first().isEmpty())

        wishlist.unlinkSource()
        wishlist.applySource(expected, remote, expected)
        assertEquals(null, wishlist.source.first())
        assertTrue(wishlist.items.first().isEmpty())
    }

    @Test
    fun `price history is removed when a card leaves the wish list`() = runBlocking {
        val cache = RoomCardPriceCacheRepository(db, TestData.CLOCK)
        val ranges = CardPriceRanges(PriceRange(100, 200), null)
        wishlist.add("Opt")
        wishlist.add("Shock")
        cache.saveRanges("Opt", ranges, "TOPdeck")
        cache.saveRanges("Shock", ranges, "TOPdeck")
        assertEquals(1, cache.observeHistory("Opt").first().size)

        wishlist.setQuantity("Opt", 0)
        assertTrue(cache.observeHistory("Opt").first().isEmpty())
        assertEquals(1, cache.observeHistory("Shock").first().size)

        wishlist.add("Opt")
        cache.saveRanges("Opt", ranges, "TOPdeck")
        wishlist.replaceAll(listOf(WishlistItem("Opt", 2)))
        assertTrue(cache.observeHistory("Shock").first().isEmpty())
        assertEquals(1, cache.observeHistory("Opt").first().size)
    }

    @Test
    fun `seen auction lots of a removed card are forgotten with its price history`() = runBlocking {
        wishlist.add("Opt")
        wishlist.add("Shock")
        db.wishlistSeenAuctionDao().insertAll(
            listOf(
                ru.nyxsed.combobreaker.core.database.entity.WishlistSeenAuctionEntity("10", "opt", 1),
                ru.nyxsed.combobreaker.core.database.entity.WishlistSeenAuctionEntity("11", "shock", 1),
            ),
        )

        wishlist.setQuantity("Opt", 0)

        assertEquals(listOf("11"), db.wishlistSeenAuctionDao().all().map { it.auctionId })
    }

    @Test
    fun `price history of cards dropped by the source is removed as well`() = runBlocking {
        val cache = RoomCardPriceCacheRepository(db, TestData.CLOCK)
        val ranges = CardPriceRanges(PriceRange(100, 200), null)
        val source = WishlistSource("abc", "https://moxfield.com/decks/abc", lastSyncedAt = Instant.EPOCH)
        wishlist.add("Manual")
        wishlist.applySource(source, listOf(WishlistItem("Opt", 1, manual = false), WishlistItem("Shock", 1, manual = false)))
        listOf("Manual", "Opt", "Shock").forEach { cache.saveRanges(it, ranges, "TOPdeck") }

        wishlist.applySource(
            source.copy(lastSyncedAt = Instant.ofEpochSecond(1)),
            listOf(WishlistItem("Opt", 1, manual = false)),
        )
        assertTrue(cache.observeHistory("Shock").first().isEmpty())
        assertTrue(cache.observeHistory("Manual").first().isNotEmpty())
        assertEquals(1, cache.observeHistory("Opt").first().size)

        wishlist.overwriteFromSource(source.copy(lastSyncedAt = Instant.ofEpochSecond(2)), listOf(WishlistItem("Manual", 1, manual = false)))
        assertTrue(cache.observeHistory("Opt").first().isEmpty())
        assertEquals(1, cache.observeHistory("Manual").first().size)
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

    @Test
    fun `changes show what was added and removed compared with the source snapshot`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.applySource(
            source,
            listOf(WishlistItem("Opt", 2, manual = false), WishlistItem("Shock", 1, manual = false)),
        )
        assertTrue(wishlist.changes.first().isEmpty)

        wishlist.add("Sol Ring")
        wishlist.setQuantity("Opt", 1)
        wishlist.setQuantity("Shock", 0)

        val changes = wishlist.changes.first()
        assertEquals(listOf(WishlistChange("Sol Ring", 1)), changes.added)
        assertEquals(
            listOf(WishlistChange("Opt", 1), WishlistChange("Shock", 1)),
            changes.removed,
        )
    }

    @Test
    fun `a refresh keeps an added card in the changes and re-adds a deleted source card`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.applySource(source, listOf(WishlistItem("Opt", 2, manual = false)))
        wishlist.add("Sol Ring")
        wishlist.setQuantity("Opt", 0)

        wishlist.applySource(
            source.copy(lastSyncedAt = Instant.ofEpochMilli(20)),
            listOf(WishlistItem("Opt", 2, manual = false)),
        )

        val changes = wishlist.changes.first()
        assertEquals(listOf(WishlistChange("Sol Ring", 1)), changes.added)
        assertTrue(changes.removed.isEmpty())
        assertEquals(listOf("Sol Ring", "Opt"), wishlist.items.first().map { it.name })
    }

    @Test
    fun `adding one copy to a source card shows a difference of one copy`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.applySource(source, listOf(WishlistItem("Wasteland", 1, manual = false)))

        wishlist.add("Wasteland")

        val changes = wishlist.changes.first()
        assertEquals(listOf(WishlistChange("Wasteland", 1)), changes.added)
        assertTrue(changes.removed.isEmpty())
    }

    @Test
    fun `overwriting from the source drops app changes and clears the differences`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.applySource(source, listOf(WishlistItem("Opt", 2, manual = false)))
        wishlist.add("Sol Ring")
        wishlist.setQuantity("Opt", 4)

        val remote = listOf(
            WishlistItem("Opt", 2, manual = false),
            WishlistItem("Shock", 1, manual = false),
        )
        assertTrue(wishlist.overwriteFromSource(source.copy(lastSyncedAt = Instant.ofEpochMilli(20)), remote) is AppResult.Success)

        assertEquals(remote, wishlist.items.first())
        assertTrue(wishlist.changes.first().isEmpty)
    }

    @Test
    fun `unlinking clears the changes`() = runBlocking {
        val source = WishlistSource(
            publicId = "abc",
            url = "https://moxfield.com/decks/abc",
            lastSyncedAt = Instant.ofEpochMilli(10),
        )
        wishlist.applySource(source, listOf(WishlistItem("Opt", 2, manual = false)))
        wishlist.add("Sol Ring")

        wishlist.unlinkSource()

        assertTrue(wishlist.changes.first().isEmpty)
    }
}
