package ru.nyxsed.combobreaker.feature.sideboardassistant

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupRepository
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository.OfflineAiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupRevision
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PendingPlan
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.StoredResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LLMProviders
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveDraftResult
import ru.nyxsed.combobreaker.testutil.FakeAiSettingsRepository
import ru.nyxsed.combobreaker.testutil.FakeApiKeyStore
import ru.nyxsed.combobreaker.testutil.TestData
import ru.nyxsed.combobreaker.testutil.TestSideboardAi

/** What is saved without asking, on a real SQLite database: nothing of the user is overwritten. */
@RunWith(RobolectricTestRunner::class)
class AutoSaveAiMatchupTest {

    private lateinit var db: ComboBreakerDatabase
    private lateinit var matchups: OfflineMatchupRepository
    private lateinit var ai: OfflineAiMatchupRepository
    private lateinit var side: TestSideboardAi
    private lateinit var decks: OfflineDeckRepository
    private var deckId = 0L

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
        decks = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector())
        matchups = OfflineMatchupRepository(db, TestData.CLOCK)
        ai = OfflineAiMatchupRepository(db)
        side = TestSideboardAi(
            CoroutineScope(Dispatchers.Unconfined), decks, matchups, ai,
            GenerateAiAnswerUseCase(FakeAiSettingsRepository(), FakeApiKeyStore(), LLMProviders(emptyList()), TestData.CLOCK),
        )
        val created = decks.createDeck(
            DeckContent(
                name = "Burn",
                format = DeckFormat.PAUPER,
                description = null,
                source = DeckSource(DeckSourceType.TEXT),
                cards = listOf(
                    ImportedDeckCard("Lightning Bolt", 4, DeckBoard.MAIN),
                    ImportedDeckCard("Mountain", 56, DeckBoard.MAIN),
                    ImportedDeckCard("Pyroblast", 3, DeckBoard.SIDEBOARD),
                ),
                replacedBoards = DeckBoard.entries.toSet(),
            ),
        )
        deckId = (created as AppResult.Success).data
    }

    @After
    fun tearDown() = db.close()

    private suspend fun all(): List<MatchupPlan> = matchups.observeDeckMatchups(deckId).first()

    private suspend fun info() = ai.observeDeckInfo(deckId).first()

    private suspend fun manual(opponent: String, notes: String? = "My own plan"): Long =
        (matchups.createMatchup(MatchupContent(deckId, opponent, DeckFormat.PAUPER, notes, emptyList())) as AppResult.Success)
            .data

    /** Saves the answer of the AI to a request with [parameters]. */
    private suspend fun save(parameters: RequestParameters): Long {
        val snapshot = ObserveDeckSnapshotUseCase(decks)(deckId).first()
        val bolt = snapshot.cards.first { it.name == "Lightning Bolt" }.ref
        val pyroblast = snapshot.cards.first { it.name == "Pyroblast" }.ref
        fun variant() = """{"in":[{"cardRef":"$pyroblast","quantity":2,"reason":"Counters."}],
            "out":[{"cardRef":"$bolt","quantity":2,"reason":"Slow."}],"gamePlan":"Be patient."}"""
        val text = """{"schemaVersion":2,"deckFingerprint":"${snapshot.fingerprint}",
            "matchup":{"name":"${parameters.opponentName}","format":"pauper"},
            "onThePlay":${variant()},"onTheDraw":${variant()},"assumptions":[],"warnings":[],"sources":[]}"""
        val response = StoredResponse(text, AIInteractionMode.API, generatedAtMillis = 5)
        val reading = checkNotNull(side.readPlan(response, parameters, false, snapshot))
        val draft = reading.draft
        val result = side.autoSave.save(deckId, draft, parameters, checkNotNull(draft.generation))
        assertTrue("$result ${reading.validation.errors}", result is SaveDraftResult.Saved)
        return (result as SaveDraftResult.Saved).matchupId
    }

    @Test
    fun `a new plan of a filled manual matchup becomes its AI version and keeps the manual plan`() = runBlocking {
        val own = manual("Mono-Blue")

        val saved = save(RequestParameters(opponentName = "mono blue"))

        assertEquals(own, saved)
        assertEquals(1, all().size)
        val versions = ai.observeVersions(own).first()
        assertEquals(2, versions.size)
        val active = versions.first()
        assertTrue(active.isActive)
        assertFalse(active.info!!.isCopy)
        val baseline = versions.last()
        assertFalse(baseline.isActive)
        assertEquals(null, baseline.info)
        assertEquals("My own plan", baseline.plan?.notes)
        assertEquals("Be patient.", all().single().matchup.notes)
        assertEquals(4, active.plan!!.entries.size)
    }

    @Test
    fun `a first matchup is not a copy`() = runBlocking {
        val saved = save(RequestParameters(opponentName = "Elves"))

        assertEquals(1, all().size)
        assertFalse(info().getValue(saved).isCopy)
        assertEquals(1, ai.observeVersions(saved).first().size)
    }

    @Test
    fun `an empty matchup is filled in place and is empty no more`() = runBlocking {
        assertTrue(
            side.autoSave.createEmpty(
                deckId,
                RequestParameters(opponentName = "Elves", opponentDescription = "Go wide"),
                PendingPlan.NOT_REQUESTED,
            ),
        )
        val empty = all().single()
        assertEquals(PendingPlan.NOT_REQUESTED, info().getValue(empty.matchup.id).pending)
        assertEquals("Go wide", info().getValue(empty.matchup.id).opponentDescription)

        val saved = save(RequestParameters(opponentName = "Elves"))

        assertEquals(empty.matchup.id, saved)
        assertEquals(1, all().size)
        assertEquals(null, info().getValue(saved).pending)
        assertTrue(all().single().changes.isNotEmpty())
    }

    @Test
    fun `a new plan of a filled matchup replaces its plan and keeps the old generation`() = runBlocking {
        val own = manual("Elves")

        val saved = save(RequestParameters(opponentName = "Elves", revision = MatchupRevision(own)))

        assertEquals(own, saved)
        assertEquals(1, all().size)
        assertEquals("Be patient.", all().single().matchup.notes)
        val versions = ai.observeVersions(own).first()
        assertEquals(2, versions.size)
        val active = versions.single { it.isActive }
        assertFalse(active.info!!.isCopy)
        assertEquals("My own plan", versions.single { !it.isActive }.plan?.notes)
    }

    @Test
    fun `a second AI generation becomes another version of the same matchup`() = runBlocking {
        val first = save(RequestParameters(opponentName = "Elves"))
        val second = save(RequestParameters(opponentName = "Elves", revision = MatchupRevision(first)))

        assertEquals(first, second)
        assertEquals(1, all().size)
        val versions = ai.observeVersions(first).first()
        assertEquals(2, versions.size)
        assertEquals(1, versions.count { it.isActive })
        assertTrue(versions.first().isActive)
        assertEquals(setOf("Be patient."), versions.mapNotNull { it.plan?.notes }.toSet())
    }

    @Test
    fun `no empty matchup is made beside one of the same opponent`() = runBlocking {
        manual("Elves")

        val isCreated = side.autoSave.createEmpty(
            deckId, RequestParameters(opponentName = "ELVES"), PendingPlan.API_ERROR,
        )

        assertFalse(isCreated)
        assertEquals(1, all().size)
    }
}
