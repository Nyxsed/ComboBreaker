package ru.nyxsed.combobreaker.core.database

import ru.nyxsed.combobreaker.core.model.PlayOrder
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupCommentRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupRepository
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardIssue
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveMatchupOverviewsUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.SideboardAction.IN
import ru.nyxsed.combobreaker.core.model.SideboardAction.OUT
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * Integration tests of matchups on a real SQLite database stored in a file (so that it can be
 * closed and reopened, like after an app restart).
 */
@RunWith(RobolectricTestRunner::class)
class MatchupRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "matchup-test.db"

    private lateinit var db: ComboBreakerDatabase
    private lateinit var decks: OfflineDeckRepository
    private lateinit var matchups: OfflineMatchupRepository
    private lateinit var save: SaveMatchupUseCase
    private lateinit var overviews: ObserveMatchupOverviewsUseCase

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
        open()
    }

    private fun open() {
        db = Room.databaseBuilder(context, ComboBreakerDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        decks = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector())
        matchups = OfflineMatchupRepository(db, TestData.CLOCK)
        save = SaveMatchupUseCase(decks, matchups)
        overviews = ObserveMatchupOverviewsUseCase(decks, matchups)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun deckContent(vararg cards: ImportedDeckCard) = DeckContent(
        name = "Deck",
        format = DeckFormat.PAUPER,
        description = null,
        source = DeckSource(DeckSourceType.TEXT),
        cards = cards.toList(),
        replacedBoards = DeckBoard.entries.toSet(),
    )

    private suspend fun createDeck(): Long = (decks.createDeck(
        deckContent(
            ImportedDeckCard("Lightning Bolt", 4, DeckBoard.MAIN),
            ImportedDeckCard("Lava Spike", 4, DeckBoard.MAIN),
            ImportedDeckCard("Pyroblast", 3, DeckBoard.SIDEBOARD),
        ),
    ) as AppResult.Success).data

    private suspend fun cardId(name: String) = db.cardDao().getByName(name)!!.id

    private suspend fun content(deckId: Long, opponent: String, vararg entries: SideboardEntry, notes: String? = null) =
        MatchupContent(deckId, opponent, DeckFormat.PAUPER, notes, entries.toList())

    private fun AppResult<Long>.id() = (this as AppResult.Success).data

    private suspend fun plansOf(deckId: Long) = matchups.observeDeckMatchups(deckId).first()

    @Test
    fun commentsSurviveReopenAndNewPlans_andDieOnlyWithTheirMatchup() = runTest {
        val deckId = createDeck()
        val id = save(null, content(deckId, "Tron")).id()
        var comments = OfflineMatchupCommentRepository(db, TestData.CLOCK)
        comments.addComment(id, "  First game\nwas close  ")
        comments.addComment(id, "Second")
        assertEquals(AppResult.Failure(AppError.InvalidData), comments.addComment(id, " \n "))
        assertEquals(AppResult.Failure(AppError.NotFound), comments.addComment(999, "No such matchup"))

        // A new plan of the matchup replaces its cards, not what the player wrote.
        save(id, content(deckId, "Tron", SideboardEntry(cardId("Pyroblast"), IN, 1))).id()
        db.close()
        open()
        comments = OfflineMatchupCommentRepository(db, TestData.CLOCK)
        val stored = comments.observeComments(id).first()
        assertEquals(listOf("First game\nwas close", "Second"), stored.map { it.text })

        comments.updateComment(stored[0].id, "Edited")
        comments.deleteComment(stored[1].id)
        assertEquals(listOf("Edited"), comments.observeComments(id).first().map { it.text })

        val copy = matchups.copyMatchup(id, "Tron copy").id()
        assertTrue(comments.observeComments(copy).first().isEmpty())
        matchups.deleteMatchup(id)
        assertTrue(comments.observeComments(id).first().isEmpty())
    }

    @Test
    fun severalMatchupsPerDeck_andSameArchetypeDiffersBetweenDecks() = runTest {
        val first = createDeck()
        val second = createDeck()
        val pyro = cardId("Pyroblast")

        save(null, content(first, "Tron", SideboardEntry(pyro, IN, 3), notes = "first plan")).id()
        save(null, content(first, "Elves")).id()
        save(null, content(second, "Tron", SideboardEntry(pyro, IN, 1), notes = "second plan")).id()

        assertEquals(listOf("Elves", "Tron"), plansOf(first).map { it.matchup.opponentName })
        val secondTron = plansOf(second).single()
        assertEquals(second, secondTron.matchup.deckId)
        assertEquals("second plan", secondTron.matchup.notes)
        assertEquals(1, secondTron.totalIn(PlayOrder.ON_THE_PLAY))
    }

    @Test
    fun createdMatchupSurvivesDatabaseReopen() = runTest {
        val deckId = createDeck()
        val id = save(
            null,
            content(
                deckId, "  Blue Tron  ",
                SideboardEntry(cardId("Pyroblast"), IN, 2),
                SideboardEntry(cardId("Lava Spike"), OUT, 2),
                notes = "Play: be fast.\nDraw: keep Pyroblast.",
            ),
        ).id()

        db.close()
        open()

        val plan = plansOf(deckId).single()
        assertEquals(id, plan.matchup.id)
        assertEquals("Blue Tron", plan.matchup.opponentName)
        assertEquals(DeckFormat.PAUPER, plan.matchup.format)
        assertEquals("Play: be fast.\nDraw: keep Pyroblast.", plan.matchup.notes)
        assertEquals(listOf("Pyroblast" to 2), plan.cardsIn(PlayOrder.ON_THE_PLAY).map { it.card.name to it.quantity })
        assertEquals(listOf("Lava Spike" to 2), plan.cardsOut(PlayOrder.ON_THE_PLAY).map { it.card.name to it.quantity })
        assertEquals(TestData.NOW, plan.matchup.createdAt)
    }

    @Test
    fun update_replacesPlanAndMovesOnlyUpdatedAt() = runTest {
        val deckId = createDeck()
        val id = save(null, content(deckId, "Tron", SideboardEntry(cardId("Pyroblast"), IN, 3))).id()
        val later = Instant.parse("2026-03-01T00:00:00Z")
        val laterSave = SaveMatchupUseCase(decks, OfflineMatchupRepository(db, Clock.fixed(later, ZoneOffset.UTC)))

        laterSave(id, content(deckId, "Tron v2", SideboardEntry(cardId("Lightning Bolt"), OUT, 1), notes = "new advice")).id()

        val plan = plansOf(deckId).single()
        assertEquals("Tron v2", plan.matchup.opponentName)
        assertEquals("new advice", plan.matchup.notes)
        assertTrue(plan.cardsIn(PlayOrder.ON_THE_PLAY).isEmpty())
        assertEquals(listOf("Lightning Bolt"), plan.cardsOut(PlayOrder.ON_THE_PLAY).map { it.card.name })
        assertEquals(TestData.NOW, plan.matchup.createdAt)
        assertEquals(later, plan.matchup.updatedAt)
    }

    @Test
    fun invalidPlanIsNotSaved() = runTest {
        val deckId = createDeck()

        val result = save(null, content(deckId, "Tron", SideboardEntry(cardId("Pyroblast"), IN, 4)))

        assertEquals(AppResult.Failure(AppError.InvalidSideboardPlan), result)
        assertTrue(plansOf(deckId).isEmpty())
    }

    @Test
    fun matchupCannotMoveToAnotherDeck() = runTest {
        val first = createDeck()
        val second = createDeck()
        val id = save(null, content(first, "Tron")).id()

        assertEquals(AppResult.Failure(AppError.NotFound), matchups.updateMatchup(id, content(second, "Moved")))

        assertEquals(listOf("Tron"), plansOf(first).map { it.matchup.opponentName })
        assertTrue(plansOf(second).isEmpty())
    }

    @Test
    fun copyIsIndependentFromTheOriginal() = runTest {
        val deckId = createDeck()
        val id = save(null, content(deckId, "Tron", SideboardEntry(cardId("Pyroblast"), IN, 2), notes = "advice")).id()

        val copyId = matchups.copyMatchup(id, "Tron (copy)").id()
        save(copyId, content(deckId, "Tron (copy)", SideboardEntry(cardId("Pyroblast"), IN, 1))).id()

        val plans = plansOf(deckId).associateBy { it.matchup.id }
        assertEquals(2, plans.getValue(id).totalIn(PlayOrder.ON_THE_PLAY))
        assertEquals("advice", plans.getValue(id).matchup.notes)
        assertEquals(1, plans.getValue(copyId).totalIn(PlayOrder.ON_THE_PLAY))
    }

    @Test
    fun deckUpdate_keepsMatchups_andFlagsPlansThatNoLongerFit() = runTest {
        val deckId = createDeck()
        val otherDeckId = createDeck()
        val pyro = cardId("Pyroblast")
        val bolt = cardId("Lightning Bolt")
        val spike = cardId("Lava Spike")
        save(null, content(deckId, "Tron", SideboardEntry(pyro, IN, 3), SideboardEntry(spike, OUT, 3))).id()
        save(null, content(otherDeckId, "Tron", SideboardEntry(pyro, IN, 3), SideboardEntry(spike, OUT, 3))).id()

        // New list: only one Pyroblast, Lava Spike is gone.
        decks.updateDeckContent(
            deckId,
            deckContent(
                ImportedDeckCard("Lightning Bolt", 4, DeckBoard.MAIN),
                ImportedDeckCard("Pyroblast", 1, DeckBoard.SIDEBOARD),
            ),
        )

        val changed = overviews(deckId).first().single()
        assertTrue(changed.needsReview)
        assertEquals(
            setOf(SideboardIssue.TooManyCopies(pyro, IN, 3, 1), SideboardIssue.NotInSection(spike, OUT)),
            changed.validation.issues.toSet(),
        )
        // The stored plan itself is untouched, and the card name is still known.
        assertEquals(listOf("Lava Spike" to 3), changed.plan.cardsOut(PlayOrder.ON_THE_PLAY).map { it.card.name to it.quantity })
        // The other deck is not affected at all.
        assertTrue(!overviews(otherDeckId).first().single().needsReview)

        // A valid new plan can be saved over the broken one.
        save(changed.id, content(deckId, "Tron", SideboardEntry(pyro, IN, 1), SideboardEntry(bolt, OUT, 1))).id()
        assertTrue(!overviews(deckId).first().single().needsReview)
    }

    @Test
    fun deletingDeckRemovesOnlyItsMatchups() = runTest {
        val first = createDeck()
        val second = createDeck()
        val pyro = cardId("Pyroblast")
        val firstMatchup = save(null, content(first, "Tron", SideboardEntry(pyro, IN, 1))).id()
        save(null, content(second, "Tron", SideboardEntry(pyro, IN, 2))).id()

        decks.deleteDeck(first)

        assertEquals(AppResult.Failure(AppError.NotFound), matchups.getMatchup(firstMatchup))
        assertEquals(2, plansOf(second).single().totalIn(PlayOrder.ON_THE_PLAY))
    }

    @Test
    fun deleteMatchupAndMissingIds() = runTest {
        val deckId = createDeck()
        val id = save(null, content(deckId, "Tron")).id()

        assertEquals(AppResult.Success(Unit), matchups.deleteMatchup(id))
        assertEquals(AppResult.Failure(AppError.NotFound), matchups.deleteMatchup(id))
        assertEquals(AppResult.Failure(AppError.NotFound), matchups.copyMatchup(id, "x"))
        assertEquals(AppResult.Failure(AppError.NotFound), save(null, content(999, "No deck")))
        assertEquals(AppResult.Failure(AppError.OpponentNameRequired), save(null, content(deckId, "   ")))
    }
}
