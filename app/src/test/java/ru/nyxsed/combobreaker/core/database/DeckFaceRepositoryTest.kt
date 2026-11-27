package ru.nyxsed.combobreaker.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.testutil.TestData
import kotlin.random.Random

/** Face cards in a database file, which is reopened like after an app restart. */
@RunWith(RobolectricTestRunner::class)
class DeckFaceRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "face-test.db"

    private lateinit var db: ComboBreakerDatabase
    private lateinit var decks: OfflineDeckRepository

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
        open(seed = 1)
    }

    private fun open(seed: Int) {
        db = Room.databaseBuilder(context, ComboBreakerDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        decks = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector(Random(seed)))
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun entry(name: String, quantity: Int, board: DeckBoard = DeckBoard.MAIN, type: String = "Creature") =
        ImportedDeckCard(
            cardName = name,
            quantity = quantity,
            board = board,
            printing = CardPrinting(printingId = "print-$name-$board"),
            cardData = ImportedCardData(typeLine = type),
        )

    private fun content(vararg cards: ImportedDeckCard) = DeckContent(
        name = "Deck",
        format = DeckFormat.PAUPER,
        description = null,
        source = DeckSource(DeckSourceType.MOXFIELD),
        cards = cards.toList(),
        replacedBoards = DeckBoard.entries.toSet(),
    )

    /** Eight cards tied for the most copies, so a new random choice would hardly repeat. */
    private fun tiedDeck() = content(
        *(1..8).map { entry("Tied $it", 4) }.toTypedArray(),
        entry("Forest", 20, type = "Basic Land — Forest"),
    )

    private suspend fun create(content: DeckContent) = (decks.createDeck(content) as AppResult.Success).data

    private suspend fun summary(deckId: Long): DeckSummary =
        decks.observeDeckSummaries().first().single { it.deck.id == deckId }

    private suspend fun faceNames(deckId: Long) = summary(deckId).faceCards.map { it.name }

    @Test
    fun firstImport_choosesAndStoresAFaceWithItsPrinting() = runTest {
        val deckId = create(tiedDeck())

        val face = summary(deckId).faceCards.single()
        assertTrue(face.name.startsWith("Tied "))
        assertEquals("print-${face.name}-MAIN", face.printing.printingId)
        assertEquals(listOf(face.cardId), decks.observeDeck(deckId).first()!!.faceCardIds)
    }

    @Test
    fun faceSurvivesRestartAndStartupUpkeep() = runTest {
        val deckId = create(tiedDeck())
        val chosen = faceNames(deckId)

        (2..6).forEach { seed ->
            db.close()
            open(seed)
            decks.assignMissingFaceCards()
            assertEquals(chosen, faceNames(deckId))
        }
    }

    @Test
    fun reimport_keepsTheFaceWhileItsCardIsInTheDeck_andReplacesItOtherwise() = runTest {
        val deckId = create(content(entry("Old favourite", 4), entry("Other", 2)))
        assertEquals(listOf("Old favourite"), faceNames(deckId))

        // Now another card has more copies, but the face is still there.
        decks.updateDeckContent(deckId, content(entry("Old favourite", 1), entry("Other", 4)))
        assertEquals(listOf("Old favourite"), faceNames(deckId))

        decks.updateDeckContent(deckId, content(entry("Other", 4)))
        assertEquals(listOf("Other"), faceNames(deckId))

        decks.updateDeckContent(deckId, content(entry("Forest", 20, type = "Basic Land — Forest")))
        assertTrue(summary(deckId).faceCards.isEmpty())
    }

    @Test
    fun partnerCommanders_giveTwoFacesFromTheCommanderSection() = runTest {
        val deckId = create(
            content(
                entry("Thrasios", 1, DeckBoard.COMMANDER),
                entry("Kraum", 1, DeckBoard.COMMANDER),
                entry("Elf", 30),
            ),
        )

        assertEquals(listOf("Kraum", "Thrasios"), faceNames(deckId))
        assertEquals("print-Kraum-COMMANDER", summary(deckId).faceCards.first().printing.printingId)
    }

    @Test
    fun decksSavedWithoutAFaceGetOneOnce() = runTest {
        val deckId = create(tiedDeck())
        val emptyDeck = create(content(entry("Forest", 10, type = "Basic Land — Forest")))
        // Like a deck migrated from the previous database version.
        db.deckDao().setFaceCards(deckId, null, null)

        decks.assignMissingFaceCards()
        val first = faceNames(deckId)
        assertEquals(1, first.size)
        assertTrue(summary(emptyDeck).faceCards.isEmpty())

        db.close()
        open(seed = 42)
        decks.assignMissingFaceCards()
        assertEquals(first, faceNames(deckId))
    }

    @Test
    fun choosingAFaceDoesNotChangeTheDeckDate() = runTest {
        val deckId = create(tiedDeck())
        val before = decks.observeDeck(deckId).first()!!
        db.deckDao().setFaceCards(deckId, null, null)

        decks.assignMissingFaceCards()

        val after = decks.observeDeck(deckId).first()!!
        assertEquals(before.updatedAt, after.updatedAt)
        assertNotEquals(emptyList<Long>(), after.faceCardIds)
    }
}
