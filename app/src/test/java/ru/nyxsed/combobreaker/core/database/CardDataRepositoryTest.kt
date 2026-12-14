package ru.nyxsed.combobreaker.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.repository.OfflineCardRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.testutil.TestData

/** What the library keeps of Scryfall's answers: legality, the time of the answer, rulings. */
@RunWith(RobolectricTestRunner::class)
class CardDataRepositoryTest {

    private lateinit var db: ComboBreakerDatabase
    private lateinit var decks: OfflineDeckRepository
    private lateinit var cards: OfflineCardRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ComboBreakerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        decks = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector())
        cards = OfflineCardRepository(db, TestData.CLOCK)
    }

    @After
    fun tearDown() = db.close()

    private fun content(vararg entries: ImportedDeckCard, boards: Set<DeckBoard> = DeckBoard.entries.toSet()) = DeckContent(
        name = "Deck",
        format = DeckFormat.MODERN,
        description = "From the source",
        source = DeckSource(DeckSourceType.MOXFIELD, externalId = "abc"),
        cards = entries.toList(),
        replacedBoards = boards,
    )

    private suspend fun create(vararg entries: ImportedDeckCard): Long =
        (decks.createDeck(content(*entries)) as AppResult.Success).data

    private suspend fun stored(deckId: Long): List<DeckCard> = decks.observeDeckCards(deckId).first()

    @Test
    fun `legality and the time of Scryfall's answer are kept with the card`() = runTest {
        val data = ImportedCardData(
            typeLine = "Instant",
            legalities = mapOf(DeckFormat.MODERN to Legality.LEGAL, DeckFormat.LEGACY to Legality.BANNED),
        )
        val deckId = create(ImportedDeckCard("Opt", 4, DeckBoard.MAIN, cardData = data))

        val card = stored(deckId).single().card

        assertEquals(mapOf(DeckFormat.MODERN to Legality.LEGAL, DeckFormat.LEGACY to Legality.BANNED), card.legalities)
        assertEquals(TestData.NOW, card.scryfallSyncedAt)
    }

    @Test
    fun `a card from a source without legality has none and was not described by Scryfall`() = runTest {
        val deckId = create(ImportedDeckCard("Opt", 4, DeckBoard.MAIN, cardData = ImportedCardData(typeLine = "Instant")))

        val card = stored(deckId).single().card

        assertTrue(card.legalities.isEmpty())
        assertNull(card.scryfallSyncedAt)
    }

    @Test
    fun `saving card data from Scryfall keeps what the card already had`() = runTest {
        val deckId = create(ImportedDeckCard("Opt", 4, DeckBoard.MAIN, cardData = ImportedCardData(manaCost = "{U}", typeLine = "Instant")))
        val cardId = stored(deckId).single().card.id

        cards.saveCardData(mapOf(cardId to ImportedCardData(oracleId = "oracle", legalities = mapOf(DeckFormat.MODERN to Legality.LEGAL))))

        val card = stored(deckId).single().card
        assertEquals("{U}", card.manaCost)
        assertEquals("Instant", card.typeLine)
        assertEquals("oracle", card.oracleId)
        assertEquals(Legality.LEGAL, card.legalities[DeckFormat.MODERN])
    }

    @Test
    fun `rulings are replaced as a whole, newest first, and remembered as loaded`() = runTest {
        val deckId = create(ImportedDeckCard("Opt", 4, DeckBoard.MAIN))
        val cardId = stored(deckId).single().card.id
        assertNull(stored(deckId).single().card.rulingsSyncedAt)

        cards.saveRulings(cardId, listOf(CardRuling("wotc", "2019-01-01", "Old."), CardRuling("wotc", "2024-05-05", "New.")))
        assertEquals(listOf("New.", "Old."), cards.observeRulings(cardId).first().map { it.comment })
        assertNotNull(stored(deckId).single().card.rulingsSyncedAt)

        cards.saveRulings(cardId, emptyList())
        assertTrue(cards.observeRulings(cardId).first().isEmpty())
        // "No rulings" differs from "never loaded".
        assertEquals(TestData.NOW, stored(deckId).single().card.rulingsSyncedAt)
    }

    @Test
    fun `editing the cards keeps the rest of the deck and stores the data of new cards`() = runTest {
        val deckId = create(
            ImportedDeckCard("Opt", 4, DeckBoard.MAIN),
            ImportedDeckCard("Commander", 1, DeckBoard.COMMANDER),
            ImportedDeckCard("Goblin", 1, DeckBoard.TOKENS),
        )
        decks.updateNotes(deckId, "My notes")

        val data = ImportedCardData(typeLine = "Instant", legalities = mapOf(DeckFormat.MODERN to Legality.LEGAL))
        val result = decks.updateDeckCards(
            deckId,
            listOf(ImportedDeckCard("Opt", 2, DeckBoard.MAIN), ImportedDeckCard("Shock", 3, DeckBoard.MAIN, cardData = data)),
            replacedBoards = setOf(DeckBoard.MAIN, DeckBoard.SIDEBOARD),
        )

        assertTrue(result is AppResult.Success)
        val deck = decks.observeDeck(deckId).first()!!
        assertEquals("My notes", deck.notes)
        assertEquals("From the source", deck.description)
        assertEquals(DeckSourceType.MOXFIELD, deck.source.type)
        val saved = stored(deckId).associate { (it.card.name to it.board) to it }
        assertEquals(2, saved.getValue("Opt" to DeckBoard.MAIN).quantity)
        assertEquals(Legality.LEGAL, saved.getValue("Shock" to DeckBoard.MAIN).card.legalities[DeckFormat.MODERN])
        // Sections the editor does not handle stay as they were.
        assertEquals(1, saved.getValue("Commander" to DeckBoard.COMMANDER).quantity)
        assertEquals(1, saved.getValue("Goblin" to DeckBoard.TOKENS).quantity)
    }

    @Test
    fun `a protected card stays protected when the deck is saved again and can be cleared`() = runTest {
        val deckId = create(ImportedDeckCard("Land Grant", 4, DeckBoard.MAIN, isProtected = true))
        assertTrue(stored(deckId).single().isProtected)

        // An import does not know the choice, so it must not clear it.
        decks.updateDeckCards(deckId, listOf(ImportedDeckCard("Land Grant", 4, DeckBoard.MAIN)), setOf(DeckBoard.MAIN))
        assertTrue(stored(deckId).single().isProtected)

        // The editor passes the choice explicitly.
        decks.updateDeckCards(
            deckId,
            listOf(ImportedDeckCard("Land Grant", 4, DeckBoard.MAIN, isProtected = false)),
            setOf(DeckBoard.MAIN),
        )
        assertFalse(stored(deckId).single().isProtected)
    }
}
