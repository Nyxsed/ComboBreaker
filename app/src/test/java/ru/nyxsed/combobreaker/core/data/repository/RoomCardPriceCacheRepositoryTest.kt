package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceInfo
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.price.PriceRange
import ru.nyxsed.combobreaker.testutil.TestData

/** The saved price ranges of the cards in the local Room database. */
@RunWith(RobolectricTestRunner::class)
class RoomCardPriceCacheRepositoryTest {

    private lateinit var db: ComboBreakerDatabase
    private lateinit var cache: RoomCardPriceCacheRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
        cache = RoomCardPriceCacheRepository(db, TestData.CLOCK)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `a card without a saved answer has no ranges`() = runBlocking {
        assertNull(cache.observeRanges("Opt").first())
    }

    @Test
    fun `the ranges of both finishes are saved and read back`() = runBlocking {
        val ranges = CardPriceRanges(PriceRange(900, 1200), PriceRange(3000, 4500))

        assertTrue(cache.saveRanges("Opt", ranges) is AppResult.Success)

        assertEquals(ranges, cache.observeRanges("Opt").first())
    }

    @Test
    fun `a saved answer is replaced by a new one`() = runBlocking {
        cache.saveRanges("Opt", CardPriceRanges(PriceRange(1, 2), null))
        cache.saveRanges("Opt", CardPriceRanges(null, PriceRange(5, 6)))

        assertEquals(CardPriceRanges(null, PriceRange(5, 6)), cache.observeRanges("Opt").first())
    }

    @Test
    fun `no offers remove the saved answer`() = runBlocking {
        cache.saveRanges("Opt", CardPriceRanges(PriceRange(1, 2), null))

        cache.saveRanges("Opt", null)

        assertNull(cache.observeRanges("Opt").first())
    }

    @Test
    fun `the card is found however its name is written`() = runBlocking {
        cache.saveRanges("Field of the Dead", CardPriceRanges(PriceRange(1, 2), null))

        assertEquals(PriceRange(1, 2), cache.observeRanges("field of the dead").first()?.nonfoil)
        assertEquals("field of the dead", cache.info().let { (it as AppResult.Success).data.keys.single() })
    }

    @Test
    fun `saved prices remember when and from which shop they came`() = runBlocking {
        cache.saveRanges("Opt", CardPriceRanges(PriceRange(1, 2), null), source = "TOPdeck")

        val info = (cache.info() as AppResult.Success).data
        assertEquals(CardPriceInfo(TestData.NOW, "TOPdeck"), info["opt"])
    }
}
