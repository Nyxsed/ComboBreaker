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
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.testutil.TestData
import kotlin.random.Random

/** The color identity of the deck summaries, computed by the library's query. */
@RunWith(RobolectricTestRunner::class)
class DeckColorIdentityRepositoryTest {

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

    private fun entry(name: String, board: DeckBoard, vararg identity: MtgColor, type: String? = "Creature") =
        ImportedDeckCard(
            cardName = name,
            quantity = 1,
            board = board,
            cardData = type?.let { ImportedCardData(typeLine = it, colorIdentity = identity.toSet()) },
        )

    private suspend fun create(name: String, vararg cards: ImportedDeckCard) {
        decks.createDeck(
            DeckContent(
                name = name,
                format = DeckFormat.COMMANDER,
                description = null,
                source = DeckSource(DeckSourceType.TEXT),
                cards = cards.toList(),
                replacedBoards = DeckBoard.entries.toSet(),
            ),
        )
    }

    @Test
    fun `colors come from the commanders and main deck only`() = runTest {
        create(
            "Colored",
            entry("Leader", DeckBoard.COMMANDER, MtgColor.GREEN),
            entry("Spell", DeckBoard.MAIN, MtgColor.WHITE, MtgColor.GREEN),
            entry("Hate", DeckBoard.SIDEBOARD, MtgColor.BLUE),
            entry("Maybe", DeckBoard.MAYBEBOARD, MtgColor.RED),
        )
        create("Colorless", entry("Golem", DeckBoard.MAIN, type = "Artifact"))
        create("Unknown", entry("Name only", DeckBoard.MAIN, type = null))
        create("Empty")

        val colors = decks.observeDeckSummaries().first().associate { it.deck.name to it.colorIdentity }

        assertEquals(setOf(MtgColor.WHITE, MtgColor.GREEN), colors.getValue("Colored"))
        assertEquals(emptySet<MtgColor>(), colors.getValue("Colorless"))
        assertEquals(null, colors.getValue("Unknown"))
        assertEquals(null, colors.getValue("Empty"))
    }
}
