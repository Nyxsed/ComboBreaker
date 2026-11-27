package ru.nyxsed.combobreaker.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.repository.OfflineComboRepository
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckSourceEmbedded
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.ComboTemplate
import ru.nyxsed.combobreaker.core.model.ComboZone
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.MissingCard
import ru.nyxsed.combobreaker.core.model.MissingPieces
import ru.nyxsed.combobreaker.core.model.SavedComboSearch
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Instant

/** The combo cache on a real SQLite database. */
@RunWith(RobolectricTestRunner::class)
class ComboRepositoryTest {

    private lateinit var db: ComboBreakerDatabase
    private lateinit var repository: OfflineComboRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = OfflineComboRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun createDeck(): Long = db.deckDao().insert(
        DeckEntity(
            name = "Deck",
            format = DeckFormat.COMMANDER,
            source = DeckSourceEmbedded(type = DeckSourceType.MANUAL),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        ),
    )

    private fun match(id: String, category: ComboCategory = ComboCategory.INCLUDED) = ComboMatch(
        category = category,
        combo = Combo(
            id = id,
            cards = listOf(ComboCard("A", 2, true, listOf(ComboZone.HAND, ComboZone.COMMAND_ZONE), listOf("tapped"))),
            templates = listOf(ComboTemplate("Outlet", zones = listOf(ComboZone.BATTLEFIELD))),
            results = listOf("Win the game"),
            steps = "One.\nTwo.",
            manaNeeded = "{U}",
            notablePrerequisites = "Something",
            colorIdentity = "U",
            isLegalInCommander = false,
            url = "https://example.org/$id",
        ),
        missing = MissingPieces(cards = listOf(MissingCard("A", 1))),
    )

    private fun search(vararg matches: ComboMatch, fingerprint: String = "f1") = SavedComboSearch(
        providerName = "Provider",
        deckFingerprint = fingerprint,
        fetchedAt = TestData.NOW,
        matches = matches.toList(),
        isComplete = false,
        totalAvailable = 10,
    )

    @Test
    fun savedSearchIsRestoredCompletelyAndInOrder() = runTest {
        val deckId = createDeck()
        val saved = search(match("z"), match("a", ComboCategory.ALMOST_INCLUDED), match("m"))

        assertEquals(AppResult.Success(Unit), repository.saveSearch(deckId, saved))

        assertEquals(saved, repository.observeSearch(deckId).first())
        assertEquals(AppResult.Success(saved), repository.getSearch(deckId))
        assertEquals(saved.matches[1], repository.observeMatch(deckId, "a").first())
        assertNull(repository.observeMatch(deckId, "unknown").first())
    }

    @Test
    fun newSearchReplacesTheOldOne_otherDecksAreUntouched() = runTest {
        val first = createDeck()
        val second = createDeck()
        repository.saveSearch(first, search(match("a"), match("b")))
        repository.saveSearch(second, search(match("a")))

        repository.saveSearch(first, search(match("c"), fingerprint = "f2"))

        assertEquals(listOf("c"), repository.observeSearch(first).first()!!.matches.map { it.combo.id })
        assertNull(repository.observeMatch(first, "a").first())
        assertEquals("f1", repository.observeSearch(second).first()!!.deckFingerprint)
    }

    @Test
    fun emptyResultIsCachedToo() = runTest {
        val deckId = createDeck()

        repository.saveSearch(deckId, search())

        assertEquals(emptyList<ComboMatch>(), repository.observeSearch(deckId).first()!!.matches)
    }

    @Test
    fun largeResultCanBeStoredAndRead() = runTest {
        val deckId = createDeck()
        val matches = List(3_000) { match("combo-$it") }.toTypedArray()

        repository.saveSearch(deckId, search(*matches))

        assertEquals(3_000, repository.observeSearch(deckId).first()!!.matches.size)
    }

    @Test
    fun deletingTheDeckRemovesItsCache_andSavingForItFails() = runTest {
        val deckId = createDeck()
        repository.saveSearch(deckId, search(match("a")))

        db.deckDao().delete(deckId)

        assertNull(repository.observeSearch(deckId).first())
        assertNull(repository.observeMatch(deckId, "a").first())
        assertEquals(AppResult.Failure(AppError.NotFound), repository.saveSearch(deckId, search()))
    }

    @Test
    fun cacheOfAnotherFormatVersionIsIgnored() = runTest {
        val deckId = createDeck()
        repository.saveSearch(deckId, search(match("a")))

        db.openHelper.writableDatabase.execSQL("UPDATE combo_searches SET format_version = 99")

        assertEquals(AppResult.Success(null), repository.getSearch(deckId))
    }
}
