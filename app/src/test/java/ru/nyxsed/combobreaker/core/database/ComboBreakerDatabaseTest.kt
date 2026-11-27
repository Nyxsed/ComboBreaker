package ru.nyxsed.combobreaker.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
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
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckSourceEmbedded
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupSideboardChangeEntity
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.model.CardFinish
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * Integration test of the Room schema (relations, constraints, queries) and of the
 * Room-backed repositories, on a real in-memory SQLite database via Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
class ComboBreakerDatabaseTest {

    private lateinit var db: ComboBreakerDatabase
    private lateinit var repository: OfflineDeckRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector())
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

    private suspend fun insertMatchup(deckId: Long, opponent: String = "Opponent"): Long = db.matchupDao().insert(
        MatchupEntity(
            deckId = deckId,
            opponentName = opponent,
            format = DeckFormat.PIONEER,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        ),
    )

    private fun content(
        cards: List<ImportedDeckCard>,
        boards: Set<DeckBoard> = DeckBoard.entries.toSet(),
        name: String = "Deck",
        source: DeckSource = DeckSource(DeckSourceType.TEXT),
    ) = DeckContent(
        name = name,
        format = DeckFormat.COMMANDER,
        description = null,
        source = source,
        cards = cards,
        replacedBoards = boards,
    )

    private fun countSideboardRows(): Int =
        db.query("SELECT COUNT(*) FROM matchup_sideboard_changes", null).use {
            it.moveToFirst()
            it.getInt(0)
        }

    private fun AppResult<Long>.id() = (this as AppResult.Success).data

    @Test
    fun importedDeck_isStoredWithAllSectionsAndIdentifiers() = runTest {
        val deckId = repository.createDeck(
            content(
                listOf(
                    ImportedDeckCard(
                        "Omnath, Locus of Creation", 1, DeckBoard.COMMANDER,
                        cardData = ImportedCardData(
                            oracleId = "oracle-1",
                            manaCost = "{R}{G}{W}{U}",
                            manaValue = 4.0,
                            typeLine = "Legendary Creature — Elemental",
                            oracleText = "Landfall",
                            colors = setOf(MtgColor.RED, MtgColor.GREEN, MtgColor.WHITE, MtgColor.BLUE),
                            colorIdentity = setOf(MtgColor.RED, MtgColor.GREEN, MtgColor.WHITE, MtgColor.BLUE),
                            layout = "normal",
                        ),
                    ),
                    ImportedDeckCard("Lurrus of the Dream-Den", 1, DeckBoard.COMPANION),
                    ImportedDeckCard(
                        "Sol Ring", 1, DeckBoard.MAIN,
                        CardPrinting(
                            sourceCardId = "src-1", printingId = "print-1", setCode = "CMM", setName = "Commander Masters",
                            collectorNumber = "400", rarity = "uncommon", finish = CardFinish.FOIL,
                        ),
                    ),
                    ImportedDeckCard("Pyroblast", 2, DeckBoard.SIDEBOARD),
                    ImportedDeckCard("Sol Ring", 1, DeckBoard.MAYBEBOARD),
                    ImportedDeckCard("Treasure", 1, DeckBoard.TOKENS),
                ),
            ),
        ).id()

        val cards = repository.observeDeckCards(deckId).first()
        assertEquals(6, cards.size)
        val solRingMain = cards.single { it.card.name == "Sol Ring" && it.board == DeckBoard.MAIN }
        assertEquals(
            CardPrinting("src-1", "print-1", "CMM", "Commander Masters", "400", "uncommon", CardFinish.FOIL),
            solRingMain.printing,
        )
        val omnath = cards.single { it.board == DeckBoard.COMMANDER }.card
        assertEquals("oracle-1", omnath.oracleId)
        assertEquals("{R}{G}{W}{U}", omnath.manaCost)
        assertEquals(4.0, omnath.manaValue)
        assertEquals("Legendary Creature — Elemental", omnath.typeLine)
        assertEquals(setOf(MtgColor.RED, MtgColor.GREEN, MtgColor.WHITE, MtgColor.BLUE), omnath.colors)
        assertEquals("normal", omnath.layout)
        // The same card in two sections is one card row.
        assertEquals(1, cards.filter { it.card.name == "Sol Ring" }.map { it.card.id }.distinct().size)

        val deck = repository.observeDeck(deckId).first()!!
        assertEquals(TestData.NOW, deck.createdAt)
        assertEquals(DeckSourceType.TEXT, deck.source.type)
    }

    private fun entry(
        name: String,
        quantity: Int,
        board: DeckBoard = DeckBoard.MAIN,
        sourceKey: String? = null,
        setCode: String? = null,
    ) = ImportedDeckCard(
        cardName = name,
        quantity = quantity,
        board = board,
        printing = setCode?.let { CardPrinting(setCode = it) } ?: CardPrinting.Unknown,
        cardData = sourceKey?.let { ImportedCardData(sourceKey = it) },
    )

    @Test
    fun decklists_containEveryDeckWithOnlyTheRequestedSections() = runTest {
        val full = repository.createDeck(
            content(
                listOf(
                    entry("Sol Ring", 1, sourceKey = "moxfield:s", setCode = "CMM"),
                    entry("Pyroblast", 2, DeckBoard.SIDEBOARD),
                    entry("Opt", 4, DeckBoard.MAYBEBOARD),
                ),
                name = "Full",
            ),
        ).id()
        val onlyMaybe = repository.createDeck(
            content(listOf(entry("Opt", 4, DeckBoard.MAYBEBOARD)), name = "Only maybeboard"),
        ).id()
        val empty = insertDeck("Empty", updatedAt = 1)
        repository.setActiveDeck(full)

        val lists = repository.observeDecklists(setOf(DeckBoard.MAIN, DeckBoard.SIDEBOARD)).first()

        assertEquals(listOf(full, onlyMaybe, empty), lists.map { it.deckId })
        assertEquals(listOf(true, false, false), lists.map { it.isActive })
        assertEquals(listOf("Pyroblast", "Sol Ring"), lists[0].cards.map { it.card.name })
        val solRing = lists[0].cards.last()
        assertEquals("moxfield:s", solRing.card.sourceKey)
        assertEquals("CMM", solRing.printing.setCode)
        assertTrue(lists[1].cards.isEmpty())
        assertTrue(lists[2].cards.isEmpty())
    }

    @Test
    fun decklists_followActiveDeckNewDeletedAndEditedDecks() = runTest {
        repository.observeDecklists(DeckBoard.entries.toSet()).test {
            assertTrue(awaitItem().isEmpty())

            val first = repository.createDeck(content(listOf(entry("Opt", 4)), name = "First")).id()
            assertEquals(listOf(first), awaitItem().map { it.deckId })

            repository.setActiveDeck(first)
            assertTrue(awaitItem().single().isActive)

            val second = repository.createDeck(content(listOf(entry("Opt", 1)), name = "Second")).id()
            assertEquals(2, awaitItem().size)

            repository.updateDeckContent(second, content(listOf(entry("Opt", 3)), name = "Renamed"))
            val edited = awaitItem().single { it.deckId == second }
            assertEquals("Renamed", edited.name)
            assertEquals(3, edited.cards.single().quantity)

            repository.deleteDeck(second)
            assertEquals(listOf(first), awaitItem().map { it.deckId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun sourceKey_isNotErasedByAnImportWithoutIt() = runTest {
        repository.createDeck(content(listOf(entry("Opt", 4, sourceKey = "moxfield:opt"))))
        val textDeck = repository.createDeck(content(listOf(entry("Opt", 4)))).id()

        assertEquals("moxfield:opt", repository.observeDeckCards(textDeck).first().single().card.sourceKey)
    }

    @Test
    fun summaries_countDeckAndSideboardAndListCommanders() = runTest {
        val older = insertDeck("Older", updatedAt = 1)
        val newer = insertDeck("Newer", updatedAt = 2)
        val bolt = insertCard("Lightning Bolt")
        val duress = insertCard("Duress")
        val commander = insertCard("Zada, Hedron Grinder")
        db.deckCardDao().upsert(
            listOf(
                DeckCardEntity(older, bolt, DeckBoard.MAIN, 4),
                DeckCardEntity(older, duress, DeckBoard.SIDEBOARD, 2),
                DeckCardEntity(older, duress, DeckBoard.MAIN, 1),
                DeckCardEntity(older, commander, DeckBoard.COMMANDER, 1),
            ),
        )

        val summaries = repository.observeDeckSummaries().first()

        assertEquals(listOf(newer, older), summaries.map { it.deck.id })
        val olderSummary = summaries.last()
        assertEquals(6, olderSummary.deckCardCount)
        assertEquals(2, olderSummary.sideboardCardCount)
        assertEquals(listOf("Zada, Hedron Grinder"), olderSummary.commanderNames)
    }

    @Test
    fun activeDeck_isExclusiveAndListedFirst() = runTest {
        val first = insertDeck("First", updatedAt = 2)
        val second = insertDeck("Second", updatedAt = 1)

        repository.setActiveDeck(first)
        repository.setActiveDeck(second)

        val summaries = repository.observeDeckSummaries().first()
        assertEquals(listOf(second, first), summaries.map { it.deck.id })
        assertEquals(listOf(true, false), summaries.map { it.deck.isActive })
        assertEquals(second, repository.observeActiveDeck().first()?.id)
        repository.deleteDeck(second)
        assertNull(repository.observeActiveDeck().first())
        assertEquals(AppResult.Failure(AppError.NotFound), repository.setActiveDeck(999))
    }

    @Test
    fun reimport_replacesOnlyProvidedSections_andKeepsNotesMatchupsAndActiveFlag() = runTest {
        val deckId = repository.createDeck(
            content(
                listOf(
                    ImportedDeckCard("Old Commander", 1, DeckBoard.COMMANDER),
                    ImportedDeckCard("Old Main Card", 4, DeckBoard.MAIN),
                    ImportedDeckCard("Hand-made Sideboard Card", 2, DeckBoard.SIDEBOARD),
                ),
            ),
        ).id()
        repository.updateNotes(deckId, "Mulligan aggressively")
        repository.setActiveDeck(deckId)
        val matchupId = insertMatchup(deckId)
        val sbCard = db.cardDao().getByName("Hand-made Sideboard Card")!!.id
        db.matchupDao().insertSideboardChanges(
            listOf(MatchupSideboardChangeEntity(matchupId = matchupId, cardId = sbCard, action = SideboardAction.IN, quantity = 2)),
        )

        val later = Instant.parse("2026-02-01T00:00:00Z")
        val laterRepository = OfflineDeckRepository(db, Clock.fixed(later, ZoneOffset.UTC), DeckFaceCardSelector())
        val moxfield = DeckSource(DeckSourceType.MOXFIELD, "https://moxfield.com/decks/x", "x", lastSyncedAt = later)
        laterRepository.updateDeckContent(
            deckId,
            content(
                listOf(
                    ImportedDeckCard("New Commander", 1, DeckBoard.COMMANDER),
                    ImportedDeckCard("New Main Card", 3, DeckBoard.MAIN),
                ),
                boards = setOf(DeckBoard.COMMANDER, DeckBoard.MAIN),
                name = "Renamed",
                source = moxfield,
            ),
        )

        val deck = repository.observeDeck(deckId).first()!!
        assertEquals("Renamed", deck.name)
        assertEquals("Mulligan aggressively", deck.notes)
        assertTrue(deck.isActive)
        assertEquals(TestData.NOW, deck.createdAt)
        assertEquals(later, deck.updatedAt)
        assertEquals(moxfield, deck.source)

        val cards = repository.observeDeckCards(deckId).first().map { it.card.name to it.board }.toSet()
        assertEquals(
            setOf(
                "New Commander" to DeckBoard.COMMANDER,
                "New Main Card" to DeckBoard.MAIN,
                "Hand-made Sideboard Card" to DeckBoard.SIDEBOARD,
            ),
            cards,
        )
        val keptMatchup = db.matchupDao().getWithChanges(matchupId)!!
        assertEquals("Opponent", keptMatchup.matchup.opponentName)
        assertEquals(1, keptMatchup.changes.size)
    }

    @Test
    fun updateOfMissingDeck_isNotFound() = runTest {
        assertEquals(
            AppResult.Failure(AppError.NotFound),
            repository.updateDeckContent(42, content(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)))),
        )
        assertEquals(AppResult.Failure(AppError.NotFound), repository.deleteDeck(42))
    }

    @Test
    fun deletingDeck_cascadesToCardsMatchupsAndSideboardPlans() = runTest {
        val deckId = insertDeck("Deck", updatedAt = 1)
        val cardId = insertCard("Abrade")
        db.deckCardDao().upsert(listOf(DeckCardEntity(deckId, cardId, DeckBoard.SIDEBOARD, 2)))
        val matchupId = insertMatchup(deckId)
        db.matchupDao().insertSideboardChanges(
            listOf(MatchupSideboardChangeEntity(matchupId = matchupId, cardId = cardId, action = SideboardAction.IN, quantity = 2)),
        )

        assertEquals(AppResult.Success(Unit), repository.deleteDeck(deckId))

        assertTrue(db.deckCardDao().observeDeckCards(deckId).first().isEmpty())
        assertNull(db.matchupDao().getWithChanges(matchupId))
        assertEquals(0, countSideboardRows())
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
        assertEquals(-1L, insertCard("sol ring"))
        assertEquals(first, db.cardDao().getByName("SOL RING")!!.id)
    }

    @Test
    fun cardData_isRefreshedByRicherSource_andNotErasedByNamesOnlySource() = runTest {
        // A text import knows only the name.
        val textDeck = repository.createDeck(content(listOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))).id()
        assertNull(repository.observeDeckCards(textDeck).first().single().card.typeLine)

        // A Moxfield import of another deck brings the card data for the shared card row.
        repository.createDeck(
            content(
                listOf(
                    ImportedDeckCard(
                        "opt", 1, DeckBoard.MAIN,
                        cardData = ImportedCardData(manaCost = "{U}", manaValue = 1.0, typeLine = "Instant", colors = setOf(MtgColor.BLUE)),
                    ),
                ),
            ),
        )
        val enriched = repository.observeDeckCards(textDeck).first().single().card
        assertEquals("Instant", enriched.typeLine)
        assertEquals("{U}", enriched.manaCost)
        assertEquals(setOf(MtgColor.BLUE), enriched.colors)

        // Another names-only import does not erase it.
        repository.createDeck(content(listOf(ImportedDeckCard("Opt", 2, DeckBoard.MAIN))))
        assertEquals("Instant", repository.observeDeckCards(textDeck).first().single().card.typeLine)
    }

    @Test
    fun deckSource_metadataIsStored() = runTest {
        val source = DeckSource(
            type = DeckSourceType.MOXFIELD,
            externalUrl = "https://moxfield.com/decks/abc",
            externalId = "abc",
            author = "Someone",
            externalUpdatedAt = Instant.parse("2026-11-25T18:30:40.707Z"),
            lastSyncedAt = TestData.NOW,
        )
        val deckId = repository.createDeck(content(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)), source = source)).id()

        assertEquals(source, repository.observeDeck(deckId).first()!!.source)
    }

    @Test
    fun updateWithoutNameAndFormat_keepsStoredOnes() = runTest {
        val deckId = repository.createDeck(content(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)), name = "Kept")).id()

        repository.updateDeckContent(
            deckId,
            content(listOf(ImportedDeckCard("Opt", 2, DeckBoard.MAIN)), boards = setOf(DeckBoard.MAIN)).copy(name = null, format = null),
        )

        val deck = repository.observeDeck(deckId).first()!!
        assertEquals("Kept", deck.name)
        assertEquals(DeckFormat.COMMANDER, deck.format)
        assertEquals(2, repository.observeDeckCards(deckId).first().single().quantity)
    }

    @Test
    fun sideboardChanges_areLoadedWithCards() = runTest {
        val deckId = insertDeck("Deck", updatedAt = 1)
        val inCard = insertCard("Pyroblast")
        val outCard = insertCard("Brainstorm")
        val matchupId = insertMatchup(deckId, "Blue deck")
        db.matchupDao().insertSideboardChanges(
            listOf(
                MatchupSideboardChangeEntity(matchupId = matchupId, cardId = outCard, action = SideboardAction.OUT, quantity = 1),
                MatchupSideboardChangeEntity(matchupId = matchupId, cardId = inCard, action = SideboardAction.IN, quantity = 2),
            ),
        )

        val changes = OfflineMatchupRepository(db, TestData.CLOCK).observeDeckMatchups(deckId).first().single().changes

        assertEquals(
            listOf("Pyroblast" to SideboardAction.IN, "Brainstorm" to SideboardAction.OUT),
            changes.map { it.card.name to it.action },
        )
    }
}
