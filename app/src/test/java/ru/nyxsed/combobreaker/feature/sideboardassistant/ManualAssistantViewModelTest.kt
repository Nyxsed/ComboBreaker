package ru.nyxsed.combobreaker.feature.sideboardassistant

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.testutil.TestSideboardAi
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObservePreparedOpponentsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindDeckMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindSameNameMatchupsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LoadMatchupRevisionUseCase
import ru.nyxsed.combobreaker.testutil.FakeMatchGameRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupCommentRepository
import org.junit.Assert.assertFalse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LLMProviders
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveApiTargetUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.PendingAiDraftStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantQuestion
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantStep
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.ImportProblem
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.PlanStatus
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.SideboardAssistantViewModel
import ru.nyxsed.combobreaker.testutil.FakeAiMatchupRepository
import ru.nyxsed.combobreaker.testutil.FakeAiSettingsRepository
import ru.nyxsed.combobreaker.testutil.FakeApiKeyStore
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.FakeMetagameRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/** The whole manual mode: prompt out, answer in, preview, save. No network exists here. */
@OptIn(ExperimentalCoroutinesApi::class)
class ManualAssistantViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val matchups = FakeMatchupRepository()
    private val ai = FakeAiMatchupRepository()
    private val comments = FakeMatchupCommentRepository()
    private val pending = PendingAiDraftStore()
    private val metagames = FakeMetagameRepository()
    private val savedState = SavedStateHandle(mapOf("deckId" to 1L))

    @Before
    fun setUp() {
        decks.decks.value = mapOf(1L to AssistantFixtures.deck)
        decks.cards.value = mapOf(1L to AssistantFixtures.cards)
    }

    private fun TestScope.viewModel(handle: SavedStateHandle = savedState): SideboardAssistantViewModel {
        val validator = SideboardRecommendationValidator()
        val observeSnapshot = ObserveDeckSnapshotUseCase(decks)
        // The manual mode needs no provider, key or setting.
        val side = TestSideboardAi(
            backgroundScope, decks, matchups, ai,
            GenerateAiAnswerUseCase(FakeAiSettingsRepository(), FakeApiKeyStore(), LLMProviders(emptyList()), TestData.CLOCK),
        )
        val viewModel = SideboardAssistantViewModel(
            handle,
            observeSnapshot,
            ai,
            PromptBuilder(),
            AiResponseParser(),
            validator,
            side.readPlan,
            side.readDiscovery,
            FindSameNameMatchupsUseCase(matchups),
            FindDeckMatchupUseCase(matchups),
            side.saveAiMatchup,
            pending,
            side.jobs,
            side.runner,
            ObserveApiTargetUseCase(FakeAiSettingsRepository(), FakeApiKeyStore()),
            TestData.CLOCK,
            LoadMatchupRevisionUseCase(matchups, comments, FakeMatchGameRepository(), ai, TestData.CLOCK),
            metagames,
            ObservePreparedOpponentsUseCase(matchups),
        )
        viewModel.uiState.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        return viewModel
    }

    private val SideboardAssistantViewModel.state get() = uiState.value

    private fun SideboardAssistantViewModel.startDirect(
        opponent: String = "Mono Blue",
        knowledge: KnowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    ) {
        onModeChosen(SideboardAssistantMode.DIRECT_MATCHUP)
        onFormChange { it.copy(opponentName = opponent, knowledgeMode = knowledge) }
        onFormSubmit()
    }

    @Test
    fun `the prompt is exported and a correct answer is previewed, not saved`() = runTest {
        val viewModel = viewModel()
        viewModel.startDirect()

        assertEquals(AssistantStep.PLAN_EXCHANGE, viewModel.state.session.step)
        assertTrue(AssistantFixtures.snapshot.fingerprint in viewModel.state.prompt!!.text)
        assertTrue("\"onTheDraw\"" in viewModel.state.prompt!!.schemaMessage)

        viewModel.onImport("```json\n${AssistantFixtures.planJson()}\n```")

        assertEquals(AssistantStep.PREVIEW, viewModel.state.session.step)
        assertEquals(PlanStatus.READY, viewModel.state.openPlan!!.status)
        assertTrue(matchups.created.isEmpty())
        assertTrue(viewModel.state.hasUnsavedResults)
    }

    @Test
    fun `discovery carries the metagame of the deck's format until it is switched off`() = runTest {
        metagames.saveMetagame(AssistantFixtures.deck.format, "Many Elves")
        val viewModel = viewModel()
        viewModel.onModeChosen(SideboardAssistantMode.MATCHUP_DISCOVERY)
        viewModel.onFormSubmit()
        assertEquals("Many Elves", viewModel.state.localMeta)
        assertTrue("Many Elves" in viewModel.state.prompt!!.text)

        viewModel.onBack()
        viewModel.onFormChange { it.copy(includeLocalMeta = false) }
        viewModel.onFormSubmit()

        assertFalse("Many Elves" in viewModel.state.prompt!!.text)
    }

    @Test
    fun `opponents that already have a matchup are not proposed again`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, deckId = 1, opponent = "mono-blue faeries"))
        val viewModel = viewModel()
        viewModel.onModeChosen(SideboardAssistantMode.MATCHUP_DISCOVERY)
        viewModel.onFormSubmit()
        assertTrue("- mono-blue faeries" in viewModel.state.prompt!!.text)

        viewModel.onImport(AssistantFixtures.discoveryJson())

        assertEquals(listOf("Elves"), viewModel.state.candidates.map { it.candidate.name })
        // Neither by hand nor by renaming does the same opponent come back.
        viewModel.onCandidateAdd("Mono Blue Faeries", "")
        viewModel.onCandidateRename(viewModel.state.candidates.single().id, "MONO BLUE FAERIES")
        assertEquals(listOf("Elves"), viewModel.state.candidates.map { it.candidate.name })

        viewModel.onCandidateToggle(viewModel.state.candidates.single().id)
        viewModel.onCandidatesConfirm()
        assertEquals(listOf("Elves"), viewModel.state.plans.map { it.item.parameters.opponentName })
    }

    @Test
    fun `a new plan of a matchup carries its plan and comments and replaces it only when chosen`() = runTest {
        matchups.plans.value = listOf(
            TestData.plan(7, deckId = 1, opponent = "Delver decks"),
            TestData.plan(8, deckId = 1, opponent = "Elves"),
        )
        comments.addComment(7, "Pyroblast was dead on the draw")
        comments.addComment(8, "A comment about Elves")
        val handle = SavedStateHandle(mapOf("deckId" to 1L, "matchupId" to 7L))
        val viewModel = viewModel(handle)

        assertEquals(AssistantStep.FORM, viewModel.state.session.step)
        assertEquals("Delver decks", viewModel.state.session.form.opponentName)
        viewModel.onFormSubmit()
        val prompt = viewModel.state.prompt!!.text
        assertTrue("=== CURRENT PLAN" in prompt)
        assertTrue("Pyroblast was dead on the draw" in prompt)
        assertFalse("A comment about Elves" in prompt)

        // The answer spells the opponent differently; the matchup keeps its name.
        viewModel.onImport(AssistantFixtures.planJson())
        assertEquals("Delver decks", viewModel.state.openPlan!!.draft!!.matchupName)

        viewModel.onEditRequest()
        assertEquals(7L, viewModel.state.editorRequest!!.matchupId)
        viewModel.onEditorOpened()

        viewModel.onSaveRequest()
        assertTrue(viewModel.state.duplicateName!!.isRevision)
        assertEquals(listOf(7L), viewModel.state.duplicateName!!.existing.map { it.matchup.id })
        assertTrue(matchups.created.isEmpty() && matchups.updated.isEmpty())
        viewModel.onDuplicateUpdate(7)
        assertEquals(listOf(7L), matchups.updated.map { it.first })
        assertTrue(matchups.created.isEmpty())
        assertEquals(2, comments.comments.value.size)
    }

    @Test
    fun `going back from the form of a new plan leaves the assistant`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, deckId = 1))
        val viewModel = viewModel(SavedStateHandle(mapOf("deckId" to 1L, "matchupId" to 7L)))

        viewModel.onBack()

        assertTrue(viewModel.state.isClosed)
    }

    @Test
    fun `an unreadable answer is explained and nothing is created`() = runTest {
        val viewModel = viewModel()
        viewModel.startDirect()

        viewModel.onImport("Bring in two Pyroblast.")

        assertEquals(ImportProblem.Unreadable(ParseError.NoJson), viewModel.state.importProblem)
        assertEquals(AssistantStep.PLAN_EXCHANGE, viewModel.state.session.step)
        assertNull(viewModel.state.openPlan!!.draft)
    }

    @Test
    fun `an answer with a wrong card is shown with its errors and cannot be saved`() = runTest {
        val viewModel = viewModel()
        viewModel.startDirect()

        viewModel.onImport(AssistantFixtures.planJson(cardsIn = """{"cardRef":"MB_001","quantity":1,"reason":"r"}"""))
        viewModel.onSaveRequest()

        assertEquals(PlanStatus.INVALID, viewModel.state.openPlan!!.status)
        assertTrue(viewModel.state.openPlan!!.validation!!.errors.isNotEmpty())
        assertTrue(matchups.created.isEmpty())
    }

    @Test
    fun `saving creates the matchup once and marks the result`() = runTest {
        val viewModel = viewModel()
        viewModel.startDirect()
        viewModel.onImport(AssistantFixtures.planJson())

        viewModel.onSaveRequest()
        viewModel.onSaveRequest()

        assertEquals(1, matchups.created.size)
        assertEquals("Mono Blue", matchups.created.single().opponentName)
        assertEquals(PlanStatus.SAVED, viewModel.state.openPlan!!.status)
        assertNotNull(viewModel.state.openPlan!!.savedMatchupId)
    }

    @Test
    fun `a matchup with the same name is never overwritten without asking`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, deckId = 1, opponent = "mono blue"))
        val viewModel = viewModel()
        viewModel.startDirect()
        viewModel.onImport(AssistantFixtures.planJson())

        viewModel.onSaveRequest()
        assertEquals(listOf(7L), viewModel.state.duplicateName!!.existing.map { it.matchup.id })
        viewModel.onDuplicateCancel()
        assertTrue(matchups.created.isEmpty() && matchups.updated.isEmpty())

        viewModel.onSaveRequest()
        viewModel.onDuplicateUpdate(7)
        assertEquals(listOf(7L), matchups.updated.map { it.first })
        assertTrue(matchups.created.isEmpty())
    }

    @Test
    fun `editing hands the unsaved draft to the ordinary editor`() = runTest {
        val viewModel = viewModel()
        viewModel.startDirect()
        viewModel.onImport(AssistantFixtures.planJson())

        viewModel.onEditRequest()

        val request = viewModel.state.editorRequest!!
        assertNull(request.matchupId)
        assertEquals("Mono Blue", pending.take(request.draftToken!!)!!.content.opponentName)
        assertTrue(matchups.created.isEmpty())
    }

    @Test
    fun `without web research sources of the answer are dropped, with it they are marked unverified`() = runTest {
        val source = """{"title":"T","url":"https://example.org/x"},{"title":"bad","url":"not a link"}"""
        val viewModel = viewModel()
        viewModel.startDirect()
        viewModel.onImport(AssistantFixtures.planJson(sources = source))

        assertTrue(viewModel.state.openPlan!!.draft!!.sources.isEmpty())
        assertEquals(2, viewModel.state.openPlan!!.ignoredSources)

        val research = viewModel(SavedStateHandle(mapOf("deckId" to 1L)))
        research.startDirect(knowledge = KnowledgeMode.WEB_RESEARCH)
        research.onImport(AssistantFixtures.planJson(sources = source))
        val draft = research.state.openPlan!!.draft!!
        assertEquals(listOf("https://example.org/x"), draft.sources.map { it.url })
        assertEquals(SourceOrigin.STATED_BY_AI, draft.sourceOrigin)
        // A pasted answer never proves that a search was made.
        assertEquals(false, draft.generation!!.usedWebResearch)
    }

    @Test
    fun `the work survives the app being stopped while the user asks another AI`() = runTest {
        viewModel().startDirect()

        val restored = viewModel(SavedStateHandle(mapOf("deckId" to 1L, "assistant_session" to savedState.get<String>("assistant_session"))))
        assertEquals(AssistantStep.PLAN_EXCHANGE, restored.state.session.step)
        restored.onImport(AssistantFixtures.planJson())

        assertEquals(PlanStatus.READY, restored.state.openPlan!!.status)
    }

    @Test
    fun `discovery proposes opponents, the user chooses, each gets its own plan`() = runTest {
        val viewModel = viewModel()
        viewModel.onModeChosen(SideboardAssistantMode.MATCHUP_DISCOVERY)
        viewModel.onFormSubmit()
        assertEquals(AssistantStep.DISCOVERY_EXCHANGE, viewModel.state.session.step)

        viewModel.onImport(AssistantFixtures.discoveryJson())

        var candidates = viewModel.state.session.candidates
        assertEquals(AssistantStep.CANDIDATES, viewModel.state.session.step)
        assertTrue("nothing is chosen or created for the user", candidates.none { it.isSelected })
        assertTrue(matchups.created.isEmpty())
        assertTrue("sources need web research", candidates.all { it.candidate.sources.isEmpty() })

        viewModel.onCandidateToggle(candidates[0].id)
        viewModel.onCandidateToggle(candidates[1].id)
        viewModel.onCandidateToggle(candidates[1].id)
        viewModel.onCandidateRename(candidates[0].id, "Faeries")
        viewModel.onCandidateRemove(candidates[1].id)
        viewModel.onCandidateAdd("Tron", "Big mana")
        candidates = viewModel.state.session.candidates
        assertEquals(listOf("Faeries" to true, "Tron" to true), candidates.map { it.candidate.name to it.isSelected })

        viewModel.onCandidatesConfirm()

        assertEquals(AssistantStep.BATCH, viewModel.state.session.step)
        assertEquals(listOf("Faeries", "Tron"), viewModel.state.plans.map { it.item.parameters.opponentName })
        assertTrue(viewModel.state.plans.all { it.status == PlanStatus.AWAITING_ANSWER })

        // One plan fails, the other is fine; the failure does not spoil it.
        val (first, second) = viewModel.state.plans.map { it.item.id }
        viewModel.onPlanOpen(first)
        assertTrue("Archetype or deck: Faeries" in viewModel.state.prompt!!.text)
        viewModel.onImport(AssistantFixtures.planJson(name = "Faeries"))
        viewModel.onBack()
        viewModel.onPlanOpen(second)
        viewModel.onImport(AssistantFixtures.planJson(name = "Tron", fingerprint = "wrong"))
        viewModel.onBack()

        assertEquals(listOf(PlanStatus.READY, PlanStatus.INVALID), viewModel.state.plans.map { it.status })
        viewModel.onPlanOpen(first)
        viewModel.onSaveRequest()
        assertEquals(listOf(PlanStatus.SAVED, PlanStatus.INVALID), viewModel.state.plans.map { it.status })
        assertEquals(1, matchups.created.size)
    }

    @Test
    fun `leaving with unsaved results asks first`() = runTest {
        val viewModel = viewModel()
        viewModel.startDirect()
        viewModel.onImport(AssistantFixtures.planJson())

        viewModel.onBack() // to the form
        viewModel.onBack() // to the mode
        viewModel.onBack() // would leave

        assertEquals(AssistantQuestion.EXIT, viewModel.state.question)
        assertEquals(false, viewModel.state.isClosed)
        viewModel.onQuestionConfirm()
        assertTrue(viewModel.state.isClosed)
    }

    @Test
    fun `regenerate and discard drop only the open result after confirmation`() = runTest {
        val viewModel = viewModel()
        viewModel.startDirect()
        viewModel.onImport(AssistantFixtures.planJson())

        viewModel.onRegenerateRequest()
        assertEquals(PlanStatus.READY, viewModel.state.openPlan!!.status)
        viewModel.onQuestionConfirm()
        assertEquals(AssistantStep.PLAN_EXCHANGE, viewModel.state.session.step)

        viewModel.onImport(AssistantFixtures.planJson())
        viewModel.onDiscardRequest()
        viewModel.onQuestionConfirm()
        assertEquals(AssistantStep.FORM, viewModel.state.session.step)
        assertTrue(viewModel.state.plans.isEmpty())
    }
}
