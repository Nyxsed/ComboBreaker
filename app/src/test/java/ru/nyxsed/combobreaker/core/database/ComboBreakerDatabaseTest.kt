package ru.nyxsed.combobreaker.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupRepository
import ru.nyxsed.combobreaker.core.database.entity.CardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckSourceEmbedded
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupSideboardChangeEntity
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.SideboardAction
import java.time.Instant

/**
 * Integration test of the Room schema (relations, constraints, queries) and of the
 * Room-backed repositories, on a real in-memory SQLite database via Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
class ComboBreakerDatabaseTest {

    private lateinit var db: ComboBreakerDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun insertDeck(name: String, updatedAt: Long): Long = db.deckDao().insert(
        DeckEntity(
            name = name,
            format = DeckFormat.PIONEER,
            source = DeckSourceEmbedded(type = DeckSourceType.MANUAL),
            createdAt = Instant.ofEpochMilli(0),
            updatedAt = Instant.ofEpochMilli(updatedAt),
        ),
    )

    private suspend fun insertCard(name: String): Long = db.cardDao().insertOrIgnore(CardEntity(name = name))

    @Test
    fun deckSummaries_countOnlyMainboardAndAreSortedByUpdate() = runTest {
        val older = insertDeck("Older", updatedAt = 1)
        val newer = insertDeck("Newer", updatedAt = 2)
        val bolt = insertCard("Lightning Bolt")
        val duress = insertCard("Duress")
        db.deckCardDao().upsert(
            listOf(
                DeckCardEntity(older, bolt, DeckBoard.MAIN, 4),
                DeckCardEntity(older, duress, DeckBoard.SIDEBOARD, 2),
                DeckCardEntity(older, duress, DeckBoard.MAIN, 1),
            ),
        )

        val summaries = OfflineDeckRepository(db.deckDao(), db.deckCardDao()).observeDeckSummaries().first()

        assertEquals(listOf(newer, older), summaries.map { it.deck.id })
        assertEquals(listOf(0, 5), summaries.map { it.mainboardCardCount })
    }

    @Test
    fun deletingDeck_cascadesToCardsMatchupsAndSideboardPlans() = runTest {
        val deckId = insertDeck("Deck", updatedAt = 1)
        val cardId = insertCard("Abrade")
        db.deckCardDao().upsert(listOf(DeckCardEntity(deckId, cardId, DeckBoard.SIDEBOARD, 2)))
        val matchupId = db.matchupDao().insert(
            MatchupEntity(
                deckId = deckId,
                opponentName = "Opponent",
                createdAt = Instant.ofEpochMilli(0),
                updatedAt = Instant.ofEpochMilli(0),
            ),
        )
        db.matchupDao().upsertSideboardChanges(
            listOf(MatchupSideboardChangeEntity(matchupId = matchupId, cardId = cardId, action = SideboardAction.IN, quantity = 2)),
        )

        db.deckDao().delete(deckId)

        assertTrue(db.deckCardDao().observeDeckCards(deckId).first().isEmpty())
        assertNull(db.matchupDao().observeMatchup(matchupId).first())
        assertTrue(db.matchupDao().observeSideboardChanges(matchupId).first().isEmpty())
        // Cards are shared and stay in the database.
        assertEquals("Abrade", db.cardDao().getById(cardId)?.name)
    }

    @Test(expected = SQLiteConstraintException::class)
    fun cardUsedInDeck_cannotBeDeleted() = runTest {
        val deckId = insertDeck("Deck", updatedAt = 1)
        val cardId = insertCard("Opt")
        db.deckCardDao().upsert(listOf(DeckCardEntity(deckId, cardId, DeckBoard.MAIN, 4)))

        db.cardDao().delete(cardId)
    }

    @Test
    fun cardNames_areUniqueCaseInsensitive() = runTest {
        val first = insertCard("Sol Ring")
        val duplicate = insertCard("sol ring")

        assertEquals(-1L, duplicate)
        assertEquals(first, db.cardDao().getByName("SOL RING")?.id)
    }

    @Test
    fun sideboardChanges_areLoadedWithCards() = runTest {
        val deckId = insertDeck("Deck", updatedAt = 1)
        val inCard = insertCard("Pyroblast")
        val outCard = insertCard("Brainstorm")
        val matchupId = db.matchupDao().insert(
            MatchupEntity(
                deckId = deckId,
                opponentName = "Blue deck",
                createdAt = Instant.ofEpochMilli(0),
                updatedAt = Instant.ofEpochMilli(0),
            ),
        )
        db.matchupDao().upsertSideboardChanges(
            listOf(
                MatchupSideboardChangeEntity(matchupId = matchupId, cardId = outCard, action = SideboardAction.OUT, quantity = 1),
                MatchupSideboardChangeEntity(matchupId = matchupId, cardId = inCard, action = SideboardAction.IN, quantity = 2),
            ),
        )

        val changes = OfflineMatchupRepository(db.matchupDao()).observeSideboardChanges(matchupId).first()

        assertEquals(
            listOf("Pyroblast" to SideboardAction.IN, "Brainstorm" to SideboardAction.OUT),
            changes.map { it.card.name to it.action },
        )
    }
}
