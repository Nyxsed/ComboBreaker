package ru.nyxsed.combobreaker.feature.deckcoach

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
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.background.ForegroundBackgroundWork
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisParser
import ru.nyxsed.combobreaker.feature.deckcoach.data.prompt.DeckCoachPromptBuilder
import ru.nyxsed.combobreaker.feature.deckcoach.data.validator.DeckAnalysisValidator
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachError
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ExternalCheck
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLegality
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.EvaluateDeckAnalysisUseCase
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.SaveDeckAnalysisUseCase
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.VerifyExternalCardsUseCase
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachFailure
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachGenerationUiState
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachQuestion
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachStep
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachTabViewModel
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.DeckCoachGenerationViewModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.AssistantFixtures
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.GeminiProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.llmHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LLMProviders
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveApiTargetUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.testutil.FakeAiSettingsRepository
import ru.nyxsed.combobreaker.testutil.FakeApiKeyStore
import ru.nyxsed.combobreaker.testutil.FakeCardCatalog
import ru.nyxsed.combobreaker.testutil.FakeDeckCoachRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeLlmProvider
import ru.nyxsed.combobreaker.testutil.FakeMetagameRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

/**
 * A deck analysis from the form to the saved report, through the API (the real Gemini provider
 * against a local server, or a controllable fake) and by hand. No real service is called.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckCoachViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val server = MockWebServer()
    private val decks = FakeDeckRepository()
    private val reports = FakeDeckCoachRepository()
    private val settings = FakeAiSettingsRepository()
    private val keys = FakeApiKeyStore()
    private val duress = CardLookup.Found(
        "Duress", "oracle", "Sorcery", emptySet(), mapOf(DeckFormat.PAUPER to CardLegality.LEGAL), "https://example.org/duress",
    )
    private val catalog = FakeCardCatalog(duress)
    private val metagames = FakeMetagameRepository()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val deck = AssistantFixtures.deck.copy(notes = "My own notes")

    @Before
    fun setUp() {
        server.start()
        decks.decks.value = mapOf(1L to deck)
        decks.cards.value = mapOf(1L to AssistantFixtures.cards)
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
    }

    private fun viewModel(
        vararg providers: LLMProvider,
        state: SavedStateHandle = SavedStateHandle(mapOf("deckId" to 1L)),
    ): DeckCoachGenerationViewModel {
        val observeSnapshot = ObserveDeckSnapshotUseCase(decks)
        val evaluate = EvaluateDeckAnalysisUseCase(DeckAnalysisParser(AiResponseParser()), DeckAnalysisValidator())
        val viewModel = DeckCoachGenerationViewModel(
            state,
            observeSnapshot,
            decks,
            DeckCoachPromptBuilder(PromptBuilder()),
            evaluate,
            VerifyExternalCardsUseCase(catalog),
            SaveDeckAnalysisUseCase(observeSnapshot, evaluate, reports),
            GenerateAiAnswerUseCase(settings, keys, LLMProviders(providers.toList()), TestData.CLOCK),
            ObserveApiTargetUseCase(settings, keys),
            TestData.CLOCK,
            metagames,
            ForegroundBackgroundWork {},
        )
        viewModel.uiState.launchIn(scope)
        return viewModel
    }

    private val DeckCoachGenerationViewModel.state get() = uiState.value

    private suspend fun DeckCoachGenerationViewModel.await(
        condition: (CoachGenerationUiState) -> Boolean,
    ): CoachGenerationUiState = withTimeout(10_000) { uiState.first(condition) }

    private suspend fun configureApi() {
        settings.update {
            AIProviderSettings(
                isApiAllowed = true,
                provider = AIProviderType.GEMINI,
                models = mapOf(AIProviderType.GEMINI to LLMModel("m-1")),
            )
        }
        keys.save(AIProviderType.GEMINI, ApiKey("test-key"))
    }

    private fun DeckCoachGenerationViewModel.askByApi() {
        onInteractionChange(AIInteractionMode.API)
        onFormSubmit()
    }

    private fun importManually(viewModel: DeckCoachGenerationViewModel, text: String) {
        viewModel.onFormSubmit()
        viewModel.onImport(text)
    }

    private val withDuress = CoachFixtures.json(
        side = CoachFixtures.suggestion("add", CoachFixtures.named("Duress"), 2),
    )

    private fun geminiBody(text: String) =
        """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(text)}}]},"finishReason":"STOP"}],"modelVersion":"m-1-001"}"""

    @Test
    fun `the prompt carries the metagame of the deck's format until it is switched off`() = runBlocking {
        metagames.saveMetagame(deck.format, "Many Elves")
        val viewModel = viewModel()
        viewModel.onFormSubmit()

        val sent = viewModel.await { it.prompt != null }
        assertEquals("Many Elves", sent.localMeta)
        assertTrue(sent.prompt!!.content.contains("Many Elves"))

        viewModel.onParametersChange { it.copy(includeLocalMeta = false) }
        viewModel.await { state -> state.prompt?.content?.contains("Many Elves") == false }

        // The report remembers what its request carried, for the label of the alternative sideboard.
        viewModel.onImport(CoachFixtures.json())
        assertFalse(viewModel.await { it.validation != null }.validation!!.report!!.generation.usedLocalMeta)
        viewModel.onDiscardRequest()
        viewModel.onQuestionConfirm()
        viewModel.onParametersChange { it.copy(includeLocalMeta = true) }
        viewModel.await { it.session.parameters.includeLocalMeta && it.validation == null }
        importManually(viewModel, CoachFixtures.json())
        assertTrue(viewModel.await { it.validation != null }.validation!!.report!!.generation.usedLocalMeta)
    }

    @Test
    fun `a pasted answer is previewed and saved only after confirmation`() = runBlocking {
        val viewModel = viewModel()
        viewModel.onFormSubmit()
        val exchange = viewModel.await { it.prompt != null }
        assertTrue(exchange.prompt!!.content.contains("My own notes"))

        viewModel.onImport(withDuress)

        val preview = viewModel.await { it.canSave }
        assertEquals(CoachStep.PREVIEW, preview.session.step)
        assertEquals(
            ExternalCheck.VERIFIED,
            preview.validation!!.report!!.sideboardSuggestions.single().card!!.external!!.check,
        )
        assertEquals(emptyList<Any>(), reports.reports.value)

        viewModel.onSave()
        viewModel.await { it.isClosed }

        val saved = reports.reports.value.single().report
        assertEquals(CoachFixtures.snapshot.fingerprint, saved.deckFingerprint)
        assertEquals(AIInteractionMode.MANUAL, saved.generation.interaction)
        assertNull(saved.generation.provider)
        assertTrue(saved.generation.usedUserNotes)
        assertEquals(TestData.NOW.toEpochMilli(), saved.generation.createdAtMillis)
        // Neither the deck nor the player's notes are touched.
        assertEquals(deck, decks.decks.value.getValue(1))
        assertEquals(emptyList<Any>(), decks.updated)
    }

    @Test
    fun `an unreadable text stays on the exchange step with the reason`() = runBlocking {
        val viewModel = viewModel()
        viewModel.await { it.deck is UiState.Success }

        importManually(viewModel, "Sorry, I can't.")

        val state = viewModel.await { it.importError != null }
        assertEquals(CoachStep.EXCHANGE, state.session.step)
        assertNull(state.session.response)
    }

    @Test
    fun `an answer about another version of the deck cannot be saved`() = runBlocking {
        val viewModel = viewModel()
        viewModel.await { it.deck is UiState.Success }

        importManually(viewModel, CoachFixtures.json(fingerprint = "other"))

        val state = viewModel.await { it.validation != null }
        assertTrue(state.validation!!.errors.single() is CoachError.FingerprintMismatch)
        assertFalse(state.canSave)
        viewModel.onSave()
        assertEquals(emptyList<Any>(), reports.reports.value)
    }

    @Test
    fun `a deck changed during the preview blocks saving`() = runBlocking {
        val viewModel = viewModel()
        viewModel.await { it.deck is UiState.Success }
        importManually(viewModel, CoachFixtures.json())
        viewModel.await { it.canSave }

        decks.cards.value = mapOf(1L to AssistantFixtures.cards + AssistantFixtures.card(20, "Shock", 1, DeckBoard.MAIN))

        val state = viewModel.await { it.validation?.isValid == false }
        assertFalse(state.canSave)
    }

    @Test
    fun `offline, a suggested card is saved as unverified`() = runBlocking {
        catalog.isUnavailable = true
        val viewModel = viewModel()
        viewModel.await { it.deck is UiState.Success }
        importManually(viewModel, withDuress)
        viewModel.await { it.canSave }

        viewModel.onSave()
        viewModel.await { it.isClosed }

        val card = reports.reports.value.single().report.sideboardSuggestions.single().card!!.external!!
        assertEquals(ExternalCheck.UNVERIFIED, card.check)
    }

    @Test
    fun `a failed save keeps the preview and reports the error`() = runBlocking {
        reports.writeFailure = AppError.Storage
        val viewModel = viewModel()
        viewModel.await { it.deck is UiState.Success }
        importManually(viewModel, CoachFixtures.json())
        viewModel.await { it.canSave }

        viewModel.onSave()

        val state = viewModel.await { it.error != null }
        assertEquals(AppError.Storage, state.error)
        assertFalse(state.isClosed)
        assertTrue(state.canSave)
    }

    @Test
    fun `the work survives a restart of the app and its cards are checked again`() = runBlocking {
        val handle = SavedStateHandle(mapOf("deckId" to 1L))
        val first = viewModel(state = handle)
        first.await { it.deck is UiState.Success }
        importManually(first, withDuress)
        first.await { it.canSave }

        val restored = viewModel(state = handle)
        restored.await { it.validation != null }
        restored.onPreviewShown()

        val state = restored.await { current ->
            current.validation?.report?.sideboardSuggestions?.single()?.card?.external?.check == ExternalCheck.VERIFIED
        }
        assertEquals(CoachStep.PREVIEW, state.session.step)
    }

    @Test
    fun `discarding and leaving are asked about first`() = runBlocking {
        val viewModel = viewModel()
        viewModel.await { it.deck is UiState.Success }
        importManually(viewModel, CoachFixtures.json())
        viewModel.await { it.canSave }

        viewModel.onBack()
        assertEquals(CoachQuestion.EXIT, viewModel.await { it.question != null }.question)
        viewModel.onQuestionDismiss()
        viewModel.onDiscardRequest()
        viewModel.await { it.question == CoachQuestion.DISCARD }
        viewModel.onQuestionConfirm()

        val state = viewModel.await { it.session.step == CoachStep.FORM }
        assertNull(state.session.response)
        assertEquals(emptyList<Any>(), reports.reports.value)
    }

    @Test
    fun `through the API nothing is sent before the confirmation, and the answer is saved after one`() = runBlocking {
        configureApi()
        server.enqueue(MockResponse.Builder().code(200).body(geminiBody(CoachFixtures.json())).build())
        val viewModel = viewModel(GeminiProvider(llmHttpClient(OkHttpClient()), server.url("/")))
        viewModel.await { it.apiTarget.isReady && it.deck is UiState.Success }

        viewModel.askByApi()
        viewModel.await { it.isConfirmingSend }
        assertEquals(0, server.requestCount)

        viewModel.onSendConfirm()
        viewModel.await { it.canSave }
        assertEquals(1, server.requestCount)
        assertEquals(emptyList<Any>(), reports.reports.value)

        viewModel.onSave()
        viewModel.await { it.isClosed }

        val generation = reports.reports.value.single().report.generation
        assertEquals(AIInteractionMode.API, generation.interaction)
        assertEquals(AIProviderType.GEMINI, generation.provider)
        assertEquals("m-1-001", generation.model)
        assertFalse(generation.usedWebResearch)
        val body = server.takeRequest().body!!.utf8()
        assertTrue(body.contains(CoachFixtures.snapshot.fingerprint))
        assertFalse(body.contains("test-key"))
    }

    @Test
    fun `a failed request is repeated only by the player`() = runBlocking {
        configureApi()
        server.enqueue(MockResponse.Builder().code(500).body("{}").build())
        val viewModel = viewModel(GeminiProvider(llmHttpClient(OkHttpClient()), server.url("/")))
        viewModel.await { it.apiTarget.isReady && it.deck is UiState.Success }
        viewModel.askByApi()
        viewModel.await { it.isConfirmingSend }
        viewModel.onSendConfirm()

        val failed = viewModel.await { it.failure != null }
        assertTrue((failed.failure as CoachFailure.Api).error is LLMError.Server)
        assertEquals(1, server.requestCount)

        server.enqueue(MockResponse.Builder().code(200).body(geminiBody(CoachFixtures.json())).build())
        viewModel.onGenerateRequest()
        viewModel.await { it.isConfirmingSend }
        assertEquals(1, server.requestCount)
        viewModel.onSendConfirm()
        viewModel.await { it.canSave }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `stopping the wait drops the answer`() = runBlocking {
        configureApi()
        val answer = CompletableDeferred<LLMResult<LLMResponse>>()
        val provider = FakeLlmProvider().apply { this.answer = { answer.await() } }
        val viewModel = viewModel(provider)
        viewModel.await { it.apiTarget.isReady && it.deck is UiState.Success }
        viewModel.askByApi()
        viewModel.await { it.isConfirmingSend }
        viewModel.onSendConfirm()
        viewModel.await { it.isGenerating }

        viewModel.onBack()
        viewModel.await { it.question == CoachQuestion.STOP_REQUEST }
        viewModel.onQuestionConfirm()

        val state = viewModel.await { !it.isGenerating && it.session.step == CoachStep.FORM }
        assertNull(state.session.response)
        assertEquals(1, provider.requests.size)
    }

    @Test
    fun `the tab shows the newest analysis and tells when the deck has changed`() = runBlocking {
        val old = CoachFixtures.validate(CoachFixtures.json(summary = "Old.")).report!!
        reports.save(old)
        reports.save(old.copy(summary = "New."))
        val tab = CoachTabViewModel(SavedStateHandle(mapOf("deckId" to 1L)), ObserveDeckSnapshotUseCase(decks), reports)
        tab.uiState.launchIn(scope)

        val current = withTimeout(10_000) { tab.uiState.first { it.shown != null } }
        assertEquals("New.", current.shown!!.report.summary)
        assertFalse(current.isOutdated)

        tab.onVersionSelected(1)
        assertEquals("Old.", withTimeout(10_000) { tab.uiState.first { it.selectedId == 1L } }.shown!!.report.summary)

        decks.cards.value = mapOf(1L to AssistantFixtures.cards.drop(1))
        val outdated = withTimeout(10_000) { tab.uiState.first { it.isOutdated } }
        // The earlier analysis is kept and still shown.
        assertNotNull(outdated.shown)
        assertEquals(2, reports.reports.value.size)
    }
}
