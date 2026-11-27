package ru.nyxsed.combobreaker.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
import ru.nyxsed.combobreaker.testutil.TestData
import kotlin.random.Random

/** Power, toughness and flavor text through the database and back. */
@RunWith(RobolectricTestRunner::class)
class CardFiguresRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: ComboBreakerDatabase
    private lateinit var decks: OfflineDeckRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, ComboBreakerDatabase::class.java).allowMainThreadQueries().build()
        decks = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector(Random(1)))
    }

    @After
    fun tearDown() = db.close()

    private fun content(vararg cards: ImportedDeckCard) = DeckContent(
        name = "Deck",
        format = DeckFormat.PAUPER,
        description = null,
        source = DeckSource(DeckSourceType.MOXFIELD),
        cards = cards.toList(),
        replacedBoards = DeckBoard.entries.toSet(),
    )

    @Test
    fun `figures are kept on the card, the flavor text with the printing`() = runTest {
        val elf = ImportedDeckCard(
            cardName = "Elf",
            quantity = 1,
            board = DeckBoard.MAIN,
            printing = CardPrinting(setCode = "ONS", flavorText = "A story."),
            cardData = ImportedCardData(typeLine = "Creature", power = "1", toughness = "*"),
        )
        val deckId = (decks.createDeck(content(elf)) as AppResult.Success).data

        var saved = decks.observeDeckCards(deckId).first().single()
        assertEquals("1" to "*", saved.card.power to saved.card.toughness)
        assertEquals("A story.", saved.printing.flavorText)
        assertEquals("the face of the deck has it too", "A story.",
            decks.observeDeckSummaries().first().single().faceCards.single().printing.flavorText)

        // A source without the figures does not erase them.
        decks.updateDeckContent(deckId, content(ImportedDeckCard("Elf", 2, DeckBoard.MAIN, cardData = ImportedCardData())))
        saved = decks.observeDeckCards(deckId).first().single()
        assertEquals("1" to "*", saved.card.power to saved.card.toughness)
    }
}
