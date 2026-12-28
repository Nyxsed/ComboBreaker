package ru.nyxsed.combobreaker.feature.sideboardassistant

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchGameRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupCommentRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupRepository
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.MatchupAiGenerationEntity
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.map
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository.OfflineAiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveAiMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveDraftResult
import ru.nyxsed.combobreaker.testutil.TestData

/** Generations live beside their matchup: saved as history and restorable. */
@RunWith(RobolectricTestRunner::class)
class MatchupAiVersionsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: ComboBreakerDatabase
    private lateinit var decks: OfflineDeckRepository
    private lateinit var matchups: OfflineMatchupRepository
    private lateinit var ai: OfflineAiMatchupRepository
    private lateinit var observeSnapshot: ObserveDeckSnapshotUseCase
    private lateinit var save: SaveAiMatchupUseCase
    private lateinit var saveMatchup: SaveMatchupUseCase
    private var deckId = 0L

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(context, ComboBreakerDatabase::class.java).allowMainThreadQueries().build()
        decks = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector())
        matchups = OfflineMatchupRepository(db, TestData.CLOCK)
        ai = OfflineAiMatchupRepository(db)
        observeSnapshot = ObserveDeckSnapshotUseCase(decks)
        saveMatchup = SaveMatchupUseCase(decks, matchups)
        save = SaveAiMatchupUseCase(observeSnapshot, SideboardRecommendationValidator(), saveMatchup, ai)
        deckId = (decks.createDeck(content) as AppResult.Success).data
    }

    @After
    fun tearDown() = db.close()

    private val content = DeckContent(
        name = "Burn",
        format = DeckFormat.PAUPER,
        description = null,
        source = DeckSource(DeckSourceType.TEXT),
        cards = listOf(
            ImportedDeckCard("Lava Spike", 4, DeckBoard.MAIN),
            ImportedDeckCard("Mountain", 56, DeckBoard.MAIN),
            ImportedDeckCard("Pyroblast", 3, DeckBoard.SIDEBOARD),
        ),
        replacedBoards = DeckBoard.entries.toSet(),
    )

    private suspend fun snapshot(): DeckSnapshot = observeSnapshot(deckId).first()

    private suspend fun draft(quantity: Int = 2): SideboardRecommendationDraft {
        val current = snapshot()
        val spikes = current.cards.single { it.name == "Lava Spike" }.ref
        val blast = current.cards.single { it.name == "Pyroblast" }.ref
        val json = AssistantFixtures.planJson(
            fingerprint = current.fingerprint,
            name = "Mono Blue",
            cardsIn = """{"cardRef":"$blast","quantity":$quantity,"reason":"Blue spells"}""",
            cardsOut = """{"cardRef":"$spikes","quantity":$quantity,"reason":"Slow"}""",
            drawIn = """{"cardRef":"$blast","quantity":$quantity,"reason":"Blue spells"}""",
            drawOut = """{"cardRef":"$spikes","quantity":$quantity,"reason":"Slow"}""",
            gamePlan = "Plan with $quantity copies.",
        )
        return (AiResponseParser().parsePlan(json) as ParseResult.Success).value
    }

    private fun generation(draft: SideboardRecommendationDraft) = GenerationInfo(
        interaction = AIInteractionMode.MANUAL,
        generatedAtMillis = 42,
        promptVersion = 1,
        deckFingerprint = draft.deckFingerprint,
        mode = SideboardAssistantMode.DIRECT_MATCHUP,
        knowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    )

    private suspend fun saveDraft(quantity: Int = 2, replace: Long? = null): Long {
        val d = draft(quantity)
        val result = save(deckId, d, RequestParameters(opponentName = "Mono Blue"), generation(d), replace)
        return (result as SaveDraftResult.Saved).matchupId
    }

    private suspend fun plan(id: Long) = matchups.getMatchup(id).value()
    private fun <T> AppResult<T>.value(): T = (this as AppResult.Success).data

    @Test
    fun `a second generation keeps the first plan and becomes active`() = runTest {
        val id = saveDraft(quantity = 2)
        val second = saveDraft(quantity = 3, replace = id)

        assertEquals(id, second)
        val versions = ai.observeVersions(id).first()
        assertEquals(2, versions.size)
        val active = versions.first()
        assertTrue(active.isActive)
        assertEquals(3, active.plan!!.entries.first { it.action == SideboardAction.IN }.quantity)
        assertEquals("Plan with 3 copies.", active.plan!!.notes)
        val older = versions.last()
        assertFalse(older.isActive)
        assertEquals(2, older.plan!!.entries.first { it.action == SideboardAction.IN }.quantity)
        assertEquals("Plan with 2 copies.", older.plan!!.notes)
        assertEquals(3, plan(id).cardsOut(PlayOrder.ON_THE_PLAY).single().quantity)
    }

    @Test
    fun `restoring an older generation updates the plan and keeps comments and games`() = runTest {
        val id = saveDraft(quantity = 2)
        val olderId = ai.observeVersions(id).first().single().id
        OfflineMatchupCommentRepository(db, TestData.CLOCK).addComment(id, "They boarded in REB").value()
        OfflineMatchGameRepository(db, TestData.CLOCK).addGame(
            deckId, id, 1, GameResult.WIN, PlayOrder.ON_THE_PLAY, listOf("Pyroblast"),
        ).value()
        saveDraft(quantity = 3, replace = id)

        val result = ai.activateVersion(olderId) { updated -> saveMatchup(id, updated).map { } }

        assertTrue(result is AppResult.Success)
        assertEquals(2, plan(id).cardsOut(PlayOrder.ON_THE_PLAY).single().quantity)
        val versions = ai.observeVersions(id).first()
        assertEquals(2, versions.size)
        assertEquals(olderId, versions.single { it.isActive }.id)
        assertEquals(2, ai.observeDeckInfo(deckId).first().getValue(id).explanations.first().quantity)
        assertEquals(
            listOf("They boarded in REB"),
            OfflineMatchupCommentRepository(db, TestData.CLOCK).observeComments(id).first().map { it.text },
        )
        assertEquals(1, OfflineMatchGameRepository(db, TestData.CLOCK).observeGames(id).first().size)
    }

    @Test
    fun `a legacy generation gets its plan snapshot before being replaced`() = runTest {
        val manual = (matchups.createMatchup(
            MatchupContent(
                deckId, "Mono Blue", DeckFormat.PAUPER, "My old plan",
                listOf(SideboardEntry(planCardId("Pyroblast"), SideboardAction.IN, 2)),
            ),
        ) as AppResult.Success).data
        val legacyGeneration = GenerationInfo(
            interaction = AIInteractionMode.MANUAL,
            generatedAtMillis = 5,
            promptVersion = 9,
            deckFingerprint = snapshot().fingerprint,
            mode = SideboardAssistantMode.DIRECT_MATCHUP,
            knowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
        )
        db.matchupAiGenerationDao().insert(
            MatchupAiGenerationEntity(
                matchupId = manual,
                deckFingerprint = legacyGeneration.deckFingerprint,
                generatedAt = 5,
                isActive = true,
                payload = """{"generation":${Json.encodeToString(GenerationInfo.serializer(), legacyGeneration)},"explanations":[]}""",
            ),
        )

        saveDraft(quantity = 3, replace = manual)

        val versions = ai.observeVersions(manual).first()
        assertEquals(2, versions.size)
        val old = versions.single { !it.isActive }
        assertEquals("My old plan", old.plan?.notes)
        assertEquals(2, old.plan?.entries?.single()?.quantity)
        assertEquals(0, old.info!!.explanations.size)
        assertEquals(3, versions.single { it.isActive }.plan!!.entries.first { it.action == SideboardAction.IN }.quantity)
    }

    @Test
    fun `a pending row is not kept as a generation`() = runTest {
        val matchupId = (matchups.createMatchup(
            MatchupContent(deckId, "Elves", DeckFormat.PAUPER, null, emptyList()),
        ) as AppResult.Success).data
        val pendingGeneration = GenerationInfo(
            interaction = AIInteractionMode.API,
            generatedAtMillis = 1,
            promptVersion = 10,
            deckFingerprint = snapshot().fingerprint,
            mode = SideboardAssistantMode.DIRECT_MATCHUP,
            knowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
        )
        db.matchupAiGenerationDao().insert(
            MatchupAiGenerationEntity(
                matchupId = matchupId,
                deckFingerprint = pendingGeneration.deckFingerprint,
                generatedAt = 1,
                isActive = true,
                payload = """{"generation":${Json.encodeToString(GenerationInfo.serializer(), pendingGeneration)},"explanations":[],"pending":"NOT_REQUESTED"}""",
            ),
        )

        val id = saveDraft(quantity = 2, replace = matchupId)

        assertEquals(matchupId, id)
        val versions = ai.observeVersions(id).first()
        assertEquals(1, versions.size)
        assertNull(versions.single().info?.pending)
    }

    private suspend fun planCardId(name: String): Long =
        decks.observeDeckCards(deckId).first().first { it.card.name == name }.card.id
}
