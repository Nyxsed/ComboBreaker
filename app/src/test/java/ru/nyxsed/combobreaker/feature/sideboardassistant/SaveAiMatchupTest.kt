package ru.nyxsed.combobreaker.feature.sideboardassistant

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
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupRepository
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository.OfflineAiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindSameNameMatchupsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveAiMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveDraftResult
import ru.nyxsed.combobreaker.testutil.TestData

/** A confirmed draft becomes an ordinary matchup in the real database. */
@RunWith(RobolectricTestRunner::class)
class SaveAiMatchupTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: ComboBreakerDatabase
    private lateinit var decks: OfflineDeckRepository
    private lateinit var matchups: OfflineMatchupRepository
    private lateinit var ai: OfflineAiMatchupRepository
    private lateinit var observeSnapshot: ObserveDeckSnapshotUseCase
    private lateinit var save: SaveAiMatchupUseCase
    private var deckId = 0L

    private val parameters = RequestParameters(opponentName = "Mono Blue")

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(context, ComboBreakerDatabase::class.java).allowMainThreadQueries().build()
        decks = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector())
        matchups = OfflineMatchupRepository(db, TestData.CLOCK)
        ai = OfflineAiMatchupRepository(db)
        observeSnapshot = ObserveDeckSnapshotUseCase(decks)
        save = SaveAiMatchupUseCase(
            observeSnapshot, SideboardRecommendationValidator(), SaveMatchupUseCase(decks, matchups), ai,
        )
        deckId = (decks.createDeck(content(lavaSpikes = 4)) as AppResult.Success).data
    }

    @After
    fun tearDown() = db.close()

    private fun content(lavaSpikes: Int) = DeckContent(
        name = "Burn",
        format = DeckFormat.PAUPER,
        description = null,
        source = DeckSource(DeckSourceType.TEXT),
        cards = listOf(
            ImportedDeckCard("Lava Spike", lavaSpikes, DeckBoard.MAIN),
            ImportedDeckCard("Mountain", 56, DeckBoard.MAIN),
            ImportedDeckCard("Pyroblast", 3, DeckBoard.SIDEBOARD),
        ),
        replacedBoards = DeckBoard.entries.toSet(),
    )

    private suspend fun snapshot(): DeckSnapshot = observeSnapshot(deckId).first()

    private suspend fun draft(name: String = "Mono Blue"): SideboardRecommendationDraft {
        val current = snapshot()
        val spikes = current.cards.single { it.name == "Lava Spike" }.ref
        val blast = current.cards.single { it.name == "Pyroblast" }.ref
        val json = AssistantFixtures.planJson(
            fingerprint = current.fingerprint,
            name = name,
            cardsIn = """{"cardRef":"$blast","quantity":2,"reason":"Blue spells"}""",
            cardsOut = """{"cardRef":"$spikes","quantity":2,"reason":"Slow"}""",
            drawIn = """{"cardRef":"$blast","quantity":3,"reason":"More blue spells resolve"}""",
            drawOut = """{"cardRef":"$spikes","quantity":3,"reason":"Even slower"}""",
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

    private suspend fun plans() = matchups.observeDeckMatchups(deckId).first()

    @Test
    fun aDraftBecomesAMatchupWithItsPlanAdviceAndInformation() = runTest {
        val draft = draft()

        val saved = save(deckId, draft, parameters, generation(draft)) as SaveDraftResult.Saved

        val plan = plans().single()
        assertEquals(saved.matchupId, plan.matchup.id)
        assertEquals("Mono Blue", plan.matchup.opponentName)
        assertEquals(DeckFormat.PAUPER, plan.matchup.format)
        assertEquals("Hold {R} up for their key spell.", plan.matchup.notes)
        assertEquals("On the draw, keep hands with early answers.", plan.matchup.notesOnTheDraw)
        assertEquals(
            listOf(
                "ON_THE_PLAY IN Pyroblast 2",
                "ON_THE_PLAY OUT Lava Spike 2",
                "ON_THE_DRAW IN Pyroblast 3",
                "ON_THE_DRAW OUT Lava Spike 3",
            ),
            plan.changes.map { "${it.playOrder} ${it.action} ${it.card.name} ${it.quantity}" },
        )
        assertEquals(SideboardAction.IN, plan.changes.first().action)

        val info = ai.observeDeckInfo(deckId).first().getValue(saved.matchupId)
        assertEquals(generation(draft), info.generation)
        assertEquals(
            listOf(
                "ON_THE_PLAY Blue spells",
                "ON_THE_PLAY Slow",
                "ON_THE_DRAW More blue spells resolve",
                "ON_THE_DRAW Even slower",
            ),
            info.explanations.map { "${it.playOrder} ${it.reason}" },
        )
        assertEquals(listOf("A usual build"), info.assumptions)
        // The deck itself is never touched.
        assertEquals(snapshot().fingerprint, draft.deckFingerprint)
    }

    @Test
    fun aDraftForAChangedDeckIsNotSaved() = runTest {
        val draft = draft()
        decks.updateDeckContent(deckId, content(lavaSpikes = 3))

        val result = save(deckId, draft, parameters, generation(draft))

        val errors = (result as SaveDraftResult.Invalid).validation.errors
        assertTrue(errors.toString(), errors.any { it is PlanError.FingerprintMismatch })
        assertTrue(plans().isEmpty())
        assertTrue(ai.observeDeckInfo(deckId).first().isEmpty())
    }

    @Test
    fun theDeckChangingLaterKeepsTheMatchupAsItIs() = runTest {
        val draft = draft()
        val id = (save(deckId, draft, parameters, generation(draft)) as SaveDraftResult.Saved).matchupId

        decks.updateDeckContent(deckId, content(lavaSpikes = 1))

        assertEquals(2, plans().single().cardsOut(PlayOrder.ON_THE_PLAY).single().quantity)
        val info = ai.observeDeckInfo(deckId).first().getValue(id)
        assertTrue(info.generation.deckFingerprint != snapshot().fingerprint)
    }

    @Test
    fun anExistingMatchupIsOverwrittenOnlyWhenChosen() = runTest {
        val manual = (
            SaveMatchupUseCase(decks, matchups)(
                null, MatchupContent(deckId, "mono blue ", DeckFormat.PAUPER, "by hand", emptyList()),
            ) as AppResult.Success
            ).data
        val draft = draft()
        assertEquals(listOf(manual), FindSameNameMatchupsUseCase(matchups)(deckId, "Mono Blue").map { it.matchup.id })

        // "Create another" keeps the old one.
        save(deckId, draft, parameters, generation(draft))
        assertEquals(listOf("by hand", "Hold {R} up for their key spell."), plans().map { it.matchup.notes }.sortedBy { it?.length })

        // "Update" replaces the chosen one only.
        val updated = save(deckId, draft, parameters, generation(draft), replaceMatchupId = manual)
        assertEquals(SaveDraftResult.Saved(manual), updated)
        assertEquals(2, plans().size)
        assertEquals(2, ai.observeDeckInfo(deckId).first().size)
    }

    @Test
    fun severalPlansAreSavedAndDeletingAMatchupRemovesItsInformation() = runTest {
        val ids = listOf("Faeries", "Elves", "Tron").map { name ->
            val draft = draft(name)
            (save(deckId, draft, parameters, generation(draft)) as SaveDraftResult.Saved).matchupId
        }
        assertEquals(3, plans().size)

        matchups.deleteMatchup(ids.first())

        assertEquals(ids.drop(1).toSet(), ai.observeDeckInfo(deckId).first().keys)
    }

    @Test
    fun aFailureWhileSavingLeavesNothingBehind() = runTest {
        val draft = draft()

        // Updating a matchup that does not exist fails after validation.
        val result = save(deckId, draft, parameters, generation(draft), replaceMatchupId = 999)

        assertTrue(result is SaveDraftResult.Failed)
        assertTrue(plans().isEmpty())
        assertTrue(ai.observeDeckInfo(deckId).first().isEmpty())
    }
}
