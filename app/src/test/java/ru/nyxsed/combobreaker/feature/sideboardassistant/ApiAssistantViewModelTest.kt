package ru.nyxsed.combobreaker.feature.sideboardassistant

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.background.ForegroundBackgroundWork
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.DeepSeekProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.GeminiProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.OpenRouterProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.llmHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindDeckMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindSameNameMatchupsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LoadMatchupRevisionUseCase
import ru.nyxsed.combobreaker.testutil.FakeMatchupCommentRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LLMProviders
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveApiTargetUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.PendingAiDraftStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveAiMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantQuestion
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantStep
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantUiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.GenerationFailure
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.Generations
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.PlanStatus
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.SideboardAssistantViewModel
import ru.nyxsed.combobreaker.testutil.FakeAiMatchupRepository
import ru.nyxsed.combobreaker.testutil.FakeAiSettingsRepository
import ru.nyxsed.combobreaker.testutil.FakeApiKeyStore
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeLlmProvider
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.FakeMetagameRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/**
 * The API mode from the form to saved matchups: with the real providers against a local server,
 * and with a controllable fake where the order of events matters. No real service is called.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ApiAssistantViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val server = MockWebServer()
    private val decks = FakeDeckRepository()
    private val matchups = FakeMatchupRepository()
    private val ai = FakeAiMatchupRepository()
    private val settings = FakeAiSettingsRepository()
    private val keys = FakeApiKeyStore()
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Before
    fun setUp() {
        server.start()
        decks.decks.value = mapOf(1L to AssistantFixtures.deck)
        decks.cards.value = mapOf(1L to AssistantFixtures.cards)
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
    }

    private fun gemini() = GeminiProvider(llmHttpClient(OkHttpClient()), server.url("/"))

    private fun openRouter() = OpenRouterProvider(llmHttpClient(OkHttpClient()), server.url("/"))

    private suspend fun configure(provider: AIProviderType, key: String? = "test-key") {
        settings.update {
            AIProviderSettings(isApiAllowed = true, provider = provider, models = mapOf(provider to LLMModel("m-1")))
        }
        if (key != null) keys.save(provider, ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey(key))
    }

    private fun viewModel(vararg providers: LLMProvider): SideboardAssistantViewModel {
        val validator = SideboardRecommendationValidator()
        val observeSnapshot = ObserveDeckSnapshotUseCase(decks)
        val viewModel = SideboardAssistantViewModel(
            SavedStateHandle(mapOf("deckId" to 1L)),
            observeSnapshot,
            ai,
            PromptBuilder(),
            AiResponseParser(),
            validator,
            FindSameNameMatchupsUseCase(matchups),
            FindDeckMatchupUseCase(matchups),
            SaveAiMatchupUseCase(observeSnapshot, validator, SaveMatchupUseCase(decks, matchups), ai),
            PendingAiDraftStore(),
            GenerateAiAnswerUseCase(settings, keys, LLMProviders(providers.toList()), TestData.CLOCK),
            ObserveApiTargetUseCase(settings, keys),
            TestData.CLOCK,
            LoadMatchupRevisionUseCase(matchups, FakeMatchupCommentRepository(), ai, TestData.CLOCK),
            FakeMetagameRepository(),
            ForegroundBackgroundWork {},
        )
        viewModel.uiState.launchIn(scope)
        return viewModel
    }

    private val SideboardAssistantViewModel.state get() = uiState.value

    private suspend fun SideboardAssistantViewModel.await(condition: (AssistantUiState) -> Boolean): AssistantUiState =
        withTimeout(10_000) { uiState.first(condition) }

    private fun SideboardAssistantViewModel.askDirect(knowledge: KnowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE) {
        onModeChosen(SideboardAssistantMode.DIRECT_MATCHUP)
        onInteractionChange(AIInteractionMode.API)
        onFormChange { it.copy(opponentName = "Mono Blue", knowledgeMode = knowledge) }
        onFormSubmit()
    }

    private fun geminiBody(text: String): String {
        val escaped = kotlinx.serialization.json.JsonPrimitive(text).toString()
        return """{"candidates":[{"content":{"parts":[{"text":$escaped}]},"finishReason":"STOP"}],"modelVersion":"m-1-001"}"""
    }

    private fun openRouterBody(text: String): String {
        val escaped = kotlinx.serialization.json.JsonPrimitive(text).toString()
        return """{"model":"vendor/m-1","choices":[{"finish_reason":"stop","message":{"content":$escaped}}]}"""
    }

    private fun respond(code: Int, body: String) =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun `nothing is sent before the user confirms where it goes`() = runBlocking {
        configure(AIProviderType.GEMINI)
        val viewModel = viewModel(gemini())

        viewModel.askDirect()

        val state = viewModel.await { it.sendRequest != null }
        assertEquals("m-1", state.apiTarget.model!!.id)
        assertEquals(AIProviderType.GEMINI, state.apiTarget.provider)
        assertEquals(0, server.requestCount)

        viewModel.onSendDismiss()
        assertEquals(0, server.requestCount)
        assertEquals(PlanStatus.AWAITING_ANSWER, viewModel.state.openPlan!!.status)
    }

    @Test
    fun `a gemini answer is previewed and saved only on request`() = runBlocking {
        configure(AIProviderType.GEMINI)
        respond(200, geminiBody(AssistantFixtures.planJson()))
        val viewModel = viewModel(gemini())

        viewModel.askDirect()
        viewModel.onSendConfirm()
        val preview = viewModel.await { it.session.step == AssistantStep.PREVIEW }

        assertEquals(PlanStatus.READY, preview.openPlan!!.status)
        val generation = preview.openPlan!!.draft!!.generation!!
        assertEquals(AIInteractionMode.API, generation.interaction)
        assertEquals(AIProviderType.GEMINI, generation.provider)
        assertEquals("m-1-001", generation.model)
        assertTrue(matchups.created.isEmpty())

        viewModel.onSaveRequest()
        viewModel.await { it.openPlan?.status == PlanStatus.SAVED }
        assertEquals(1, matchups.created.size)
        assertFalse("test-key" in ai.info.value.values.single().toString())
    }

    @Test
    fun `an openrouter answer is previewed with only the pages the service cited`() = runBlocking {
        configure(AIProviderType.OPENROUTER)
        settings.update { it.copy(isWebSearchAllowed = true) }
        val stated = """{"title":"Invented","url":"https://example.org/invented"}"""
        val text = kotlinx.serialization.json.JsonPrimitive(AssistantFixtures.planJson(sources = stated)).toString()
        respond(
            200,
            """{"model":"vendor/m-1","choices":[{"finish_reason":"stop","message":{"content":$text,
                "annotations":[{"type":"url_citation","url_citation":{"url":"https://example.org/real","title":"Real"}}]}}]}""",
        )
        val viewModel = viewModel(openRouter())

        viewModel.askDirect(KnowledgeMode.WEB_RESEARCH)
        assertTrue(viewModel.await { it.sendRequest != null }.sendRequest!!.webSearch)
        viewModel.onSendConfirm()
        val draft = viewModel.await { it.session.step == AssistantStep.PREVIEW }.openPlan!!.draft!!

        assertEquals(listOf("https://example.org/real"), draft.sources.map { it.url })
        // The search was made now; nothing is known about when the page was published.
        assertEquals("2026-01-01", draft.sources.single().accessedAt)
        assertNull(draft.sources.single().publishedAt)
        assertEquals(SourceOrigin.PROVIDER_SEARCH, draft.sourceOrigin)
        assertTrue(draft.generation!!.usedWebResearch)
    }

    @Test
    fun `an answer without a reported search is marked as such`() = runBlocking {
        configure(AIProviderType.OPENROUTER)
        settings.update { it.copy(isWebSearchAllowed = true) }
        respond(200, openRouterBody(AssistantFixtures.planJson()))
        val viewModel = viewModel(openRouter())

        viewModel.askDirect(KnowledgeMode.WEB_RESEARCH)
        viewModel.onSendConfirm()
        val plan = viewModel.await { it.session.step == AssistantStep.PREVIEW }.openPlan!!

        assertTrue(plan.isSearchMissing)
        assertFalse(plan.draft!!.generation!!.usedWebResearch)
        assertTrue(plan.draft!!.sources.isEmpty())
    }

    @Test
    fun `a deepseek request is priced before it is sent and after the answer`() = runBlocking {
        settings.update {
            AIProviderSettings(
                isApiAllowed = true,
                provider = AIProviderType.DEEPSEEK,
                models = mapOf(AIProviderType.DEEPSEEK to LLMModel("deepseek-flash")),
            )
        }
        keys.save(AIProviderType.DEEPSEEK, ApiKey("test-key"))
        val text = kotlinx.serialization.json.JsonPrimitive(AssistantFixtures.planJson()).toString()
        respond(
            200,
            """{"model":"deepseek-flash","choices":[{"finish_reason":"stop","message":{"content":$text}}],
                "usage":{"prompt_tokens":1000,"completion_tokens":500,"prompt_cache_hit_tokens":0}}""",
        )
        val viewModel = viewModel(DeepSeekProvider(llmHttpClient(OkHttpClient()), server.url("/")))

        viewModel.askDirect()
        val estimate = viewModel.await { it.sendRequest != null }.sendRequest!!.estimate!!
        assertTrue(estimate.inputTokens > 0)
        assertEquals(AIProviderSettings.DEFAULT_MAX_OUTPUT_TOKENS, estimate.maxOutputTokens)
        viewModel.onSendConfirm()
        val cost = viewModel.await { it.session.step == AssistantStep.PREVIEW }.openPlan!!.item.response!!.cost!!

        // The test clock is outside the peak hours: 1000 * 0.15 and 500 * 0.6 per million.
        assertEquals(0.00045, cost.usd, 1e-12)
    }

    @Test
    fun `a missing key or a disabled api sends nothing`() = runBlocking {
        configure(AIProviderType.GEMINI, key = null)
        val viewModel = viewModel(gemini())

        viewModel.askDirect()
        viewModel.onSendConfirm()
        var plan = viewModel.await { it.openPlan?.status == PlanStatus.FAILED }.openPlan!!
        assertEquals(GenerationFailure.Api(LLMError.MissingKey), plan.failure)

        keys.save(AIProviderType.GEMINI, ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey("k"))
        settings.update { it.copy(isApiAllowed = false) }
        viewModel.onGenerateRequest()
        viewModel.onSendConfirm()
        plan = viewModel.await {
            it.openPlan?.failure == GenerationFailure.Api(LLMError.ApiDisabled)
        }.openPlan!!
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `a wrong key, a rate limit and an unsupported format fail without a repeat`() = runBlocking {
        configure(AIProviderType.GEMINI)
        respond(400, """{"error":{"message":"API key not valid.","details":[{"reason":"API_KEY_INVALID"}]}}""")
        val viewModel = viewModel(gemini())

        viewModel.askDirect()
        viewModel.onSendConfirm()
        var failed = viewModel.await { it.openPlan?.status == PlanStatus.FAILED }
        assertEquals(GenerationFailure.Api(LLMError.Unauthorized("API key not valid.")), failed.openPlan!!.failure)
        assertEquals(1, server.requestCount)

        respond(429, """{"error":{"message":"Quota."}}""")
        viewModel.onGenerateRequest()
        viewModel.onSendConfirm()
        failed = viewModel.await { (it.openPlan?.failure as? GenerationFailure.Api)?.error is LLMError.RateLimited }
        assertEquals(2, server.requestCount)

        respond(400, """{"error":{"message":"responseFormat is not supported"}}""")
        viewModel.onGenerateRequest()
        viewModel.onSendConfirm()
        viewModel.await {
            (it.openPlan?.failure as? GenerationFailure.Api)?.error is LLMError.UnsupportedStructuredOutput
        }
        assertEquals(3, server.requestCount)
        assertTrue(matchups.created.isEmpty())

        // The user changes the format and asks again.
        settings.update { it.copy(outputPreference = ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.OutputPreference.PROMPT_ONLY) }
        respond(200, geminiBody(AssistantFixtures.planJson()))
        viewModel.onGenerateRequest()
        viewModel.onSendConfirm()
        viewModel.await { it.session.step == AssistantStep.PREVIEW }
        Unit
    }

    @Test
    fun `without a network the api fails and the manual mode still works`() = runBlocking {
        configure(AIProviderType.OPENROUTER)
        val provider = openRouter()
        server.close()
        val viewModel = viewModel(provider)

        viewModel.askDirect()
        viewModel.onSendConfirm()
        val failed = viewModel.await { it.openPlan?.status == PlanStatus.FAILED }
        assertEquals(GenerationFailure.Api(LLMError.NoNetwork), failed.openPlan!!.failure)

        viewModel.onInteractionChange(AIInteractionMode.MANUAL)
        viewModel.onImport(AssistantFixtures.planJson())

        assertEquals(AssistantStep.PREVIEW, viewModel.state.session.step)
    }

    @Test
    fun `an answer that is not the contract is a failure, never a result`() = runBlocking {
        configure(AIProviderType.GEMINI)
        respond(200, geminiBody("Bring in two Pyroblast."))
        val viewModel = viewModel(gemini())

        viewModel.askDirect()
        viewModel.onSendConfirm()
        val plan = viewModel.await { it.openPlan?.status == PlanStatus.FAILED }.openPlan!!

        assertTrue(plan.failure is GenerationFailure.Unreadable)
        assertNull(plan.draft)
        assertNull(plan.item.response)
    }

    @Test
    fun `discovery, a partly failing batch and saving several matchups`() = runBlocking {
        configure(AIProviderType.GEMINI)
        var isElvesBroken = true
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = request.body!!.utf8()
                val answer = when {
                    "Archetype or deck: Elves" in body && isElvesBroken ->
                        return MockResponse.Builder().code(503).build()
                    "Archetype or deck: Elves" in body -> AssistantFixtures.planJson(name = "Elves")
                    "Archetype or deck: Mono Blue Faeries" in body ->
                        AssistantFixtures.planJson(name = "Mono Blue Faeries")
                    "Archetype or deck: Tron" in body -> AssistantFixtures.planJson(name = "Tron")
                    else -> AssistantFixtures.discoveryJson()
                }
                return MockResponse.Builder().body(geminiBody(answer)).build()
            }
        }
        val viewModel = viewModel(gemini())
        viewModel.onModeChosen(SideboardAssistantMode.MATCHUP_DISCOVERY)
        viewModel.onInteractionChange(AIInteractionMode.API)
        viewModel.onFormSubmit()
        viewModel.onSendConfirm()
        val found = viewModel.await { it.session.step == AssistantStep.CANDIDATES }
        val summary = found.session.discoverySummary!!
        assertEquals(AIInteractionMode.API, summary.interaction)
        assertEquals(KnowledgeMode.MODEL_KNOWLEDGE, summary.knowledgeMode)
        assertTrue(summary.receivedAtMillis > 0)
        assertFalse(summary.isSearchReported)
        found.session.candidates.forEach { viewModel.onCandidateToggle(it.id) }
        viewModel.onCandidateAdd("Tron", "Big mana")
        viewModel.onCandidatesConfirm()
        viewModel.await { it.plans.size == 3 }

        viewModel.onGenerateAllRequest()
        assertEquals(3, viewModel.await { it.sendRequest != null }.sendRequest!!.ids.size)
        viewModel.onSendConfirm()
        var state = viewModel.await { state ->
            state.generations.running.isEmpty() && state.plans.none { it.status == PlanStatus.AWAITING_ANSWER }
        }

        assertEquals(
            listOf(PlanStatus.READY, PlanStatus.FAILED, PlanStatus.READY),
            state.plans.map { it.status },
        )
        assertEquals(GenerationFailure.Api(LLMError.Server(503)), state.plans[1].failure)
        assertEquals(4, server.requestCount)

        // Only the failed one is asked again.
        isElvesBroken = false
        viewModel.onGenerateAllRequest()
        assertEquals(listOf(state.plans[1].item.id), viewModel.state.sendRequest!!.ids)
        viewModel.onSendConfirm()
        state = viewModel.await { current -> current.plans.all { it.status == PlanStatus.READY } }
        assertEquals(5, server.requestCount)

        state.plans.forEach { plan ->
            viewModel.onPlanOpen(plan.item.id)
            viewModel.await { it.openPlan?.item?.id == plan.item.id }
            viewModel.onSaveRequest()
            viewModel.await { it.openPlan?.status == PlanStatus.SAVED }
        }
        assertEquals(listOf("Mono Blue Faeries", "Elves", "Tron"), matchups.created.map { it.opponentName })
        assertEquals(3, ai.info.value.values.map { it.generation.generatedAtMillis }.toSet().size)
    }

    @Test
    fun `a batch runs two requests at a time and can be stopped`() = runBlocking {
        configure(AIProviderType.GEMINI)
        val provider = FakeLlmProvider()
        val gates = List(4) { CompletableDeferred<Unit>() }
        provider.answer = { request ->
            val index = provider.requests.indexOf(request)
            gates[index].await()
            LLMResult.Success(LLMResponse(AssistantFixtures.planJson(), "m-1"))
        }
        val viewModel = viewModel(provider)
        viewModel.onModeChosen(SideboardAssistantMode.MATCHUP_DISCOVERY)
        viewModel.onFormSubmit()
        viewModel.onImport(AssistantFixtures.discoveryJson())
        viewModel.state.session.candidates.forEach { viewModel.onCandidateToggle(it.id) }
        viewModel.onCandidateAdd("Tron", "")
        viewModel.onCandidateAdd("Affinity", "")
        viewModel.onCandidatesConfirm()
        viewModel.onInteractionChange(AIInteractionMode.API)

        viewModel.onGenerateAllRequest()
        viewModel.onSendConfirm()

        viewModel.await { it.generations.running.size == 4 }
        assertEquals(2, provider.requests.size)
        gates[0].complete(Unit)
        viewModel.await { it.generations.running.size == 3 }
        assertEquals(3, provider.requests.size)
        assertEquals(PlanStatus.READY, viewModel.state.plans[0].status)

        viewModel.onCancelGeneration()
        viewModel.await { it.generations == Generations() }
        gates.forEach { it.complete(Unit) }
        assertEquals(3, provider.requests.size)
        assertEquals(1, viewModel.state.plans.count { it.status == PlanStatus.READY })
        assertEquals(3, viewModel.state.plans.count { it.status == PlanStatus.AWAITING_ANSWER })
    }

    @Test
    fun `going back from a running request asks before dropping its answer`() = runBlocking {
        configure(AIProviderType.GEMINI)
        val provider = FakeLlmProvider()
        provider.answer = { CompletableDeferred<LLMResult<LLMResponse>>().await() }
        val viewModel = viewModel(provider)
        viewModel.askDirect()
        viewModel.onSendConfirm()
        viewModel.await { it.openPlan?.status == PlanStatus.GENERATING }

        viewModel.onBack()
        viewModel.await { it.question == AssistantQuestion.STOP_REQUEST }
        assertEquals(AssistantStep.PLAN_EXCHANGE, viewModel.state.session.step)
        viewModel.onQuestionConfirm()

        viewModel.await { it.session.step == AssistantStep.FORM && it.generations == Generations() }
        Unit
    }
}
