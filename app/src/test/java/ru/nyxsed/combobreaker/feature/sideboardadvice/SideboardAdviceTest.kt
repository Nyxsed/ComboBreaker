package ru.nyxsed.combobreaker.feature.sideboardadvice

import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLegality
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.AdviceCardPointerDto
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.ReplacementDto
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SIDEBOARD_ADVICE_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SideboardAdviceDto
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SideboardAdviceParser
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SideboardAdviceSchema
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.prompt.SideboardAdvicePromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.validator.SideboardAdviceValidator
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceCardOrigin
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceError
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceIssue
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceWarning
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceGeneration
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceParameters
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceResponse
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.StoredAdviceAnswer
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.EvaluateSideboardAdviceUseCase
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.SideboardAdviceEvaluation
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.VerifySideboardAdviceCardsUseCase
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.toAnswer
import ru.nyxsed.combobreaker.feature.sideboardassistant.AssistantFixtures
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.JsonSchema
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.contractCode
import ru.nyxsed.combobreaker.testutil.FakeCardCatalog
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.viewmodel.SideboardAdviceStep
import ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.viewmodel.SideboardAdviceViewModel
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.SideboardAdviceRunner
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LLMProviders
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveApiTargetUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.testutil.FakeAiSettingsRepository
import ru.nyxsed.combobreaker.testutil.FakeApiKeyStore
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.FakeMetagameRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.testAiJobs

class SideboardAdvicePromptAndParserTest {

    private val builder = SideboardAdvicePromptBuilder(PromptBuilder())
    private val parser = SideboardAdviceParser(AiResponseParser())

    private val snapshot = AssistantFixtures.snapshot
    private val pyro = snapshot.cards.single { it.name == "Pyroblast" }
    private val smash = snapshot.cards.single { it.name == "Smash to Smithereens" }
    private val sideBolt = snapshot.cards.single { it.section == SnapshotSection.SIDEBOARD && it.name == "Lightning Bolt" }

    private fun plan(id: Long, opponent: String, card: SnapshotCard, quantity: Int) = MatchupPlan(
        TestData.matchup(id = id, deckId = snapshot.deckId, opponent = opponent),
        listOf(
            MatchupSideboardChange(
                id = id * 10,
                matchupId = id,
                card = Card(card.cardId, card.name),
                action = SideboardAction.IN,
                quantity = quantity,
            ),
        ),
    )

    @Test
    fun `the prompt carries the deck, the current sideboard, usage counts and saved matchups`() {
        val prompt = builder.build(
            snapshot,
            listOf(
                plan(1, "Elves", pyro, 2),
                plan(2, "Goblins", smash, 1),
            ),
            SideboardAdviceParameters(answerLanguage = "Russian"),
            userNotes = null,
            formatMeta = null,
        )

        assertTrue(prompt.content.contains(snapshot.fingerprint))
        assertTrue(prompt.content.contains(pyro.ref))
        assertTrue(prompt.content.contains(smash.ref))
        assertTrue(prompt.content.contains("SB_"))
        assertTrue(prompt.content.contains("${pyro.ref} Pyroblast (3 copies in the sideboard): brought in by 1 of 2 saved matchup plans, up to 2 copies in one plan"))
        assertTrue(prompt.content.contains("${sideBolt.ref} Lightning Bolt (1 copies in the sideboard): unused: brought in by 0 of 2 saved matchup plans"))
        assertTrue(prompt.content.contains("- Elves") && prompt.content.contains("- Goblins"))
        assertTrue(prompt.content.contains("=== FORMAT ==="))
        assertTrue(prompt.content.contains("A constructed format"))
        assertTrue(prompt.content.contains("Write the texts in Russian"))
        assertTrue(prompt.content.contains("\"replacements\""))
        assertTrue(prompt.instructions.contains("Keep the sideboard size unchanged"))
    }

    @Test
    fun `notes and local metagame are sent only when asked to`() {
        val notes = "Keep the mana open on turn two."
        val meta = "Mostly burn and elves."

        val sent = builder.build(snapshot, emptyList(), SideboardAdviceParameters(), notes, meta)
        val kept = builder.build(
            snapshot, emptyList(),
            SideboardAdviceParameters(includeUserNotes = false, includeLocalMeta = false),
            notes, meta,
        )

        assertTrue(sent.content.contains(notes))
        assertTrue(sent.content.contains(meta))
        assertFalse(kept.content.contains(notes))
        assertFalse(kept.content.contains(meta))
    }

    @Test
    fun `an empty sideboard and no saved plans are stated plainly`() {
        val empty = snapshot.copy(cards = snapshot.cards.filter { it.section != SnapshotSection.SIDEBOARD })

        val prompt = builder.build(empty, emptyList(), SideboardAdviceParameters(), null, null)

        assertTrue(prompt.content.contains("(the sideboard is empty)"))
        assertFalse(prompt.content.contains("=== MATCHUPS THE SAVED PLANS ARE FOR ==="))
    }

    @Test
    fun `the schema describes exactly the fields of the DTOs and uses only supported keywords`() {
        fun check(descriptor: SerialDescriptor, schema: JsonObject, path: String) {
            assertTrue(path, schema.keys.all { it in JsonSchema.SUPPORTED_KEYWORDS || it == "const" })
            if (descriptor.kind.toString() == "CLASS") {
                val properties = schema.getValue("properties").jsonObject
                val names = (0 until descriptor.elementsCount).map { descriptor.getElementName(it) }
                assertEquals(path, names.toSet(), properties.keys)
                val required = (schema["required"] as JsonArray).map { it.jsonPrimitive.content }.toSet()
                (0 until descriptor.elementsCount).filterNot { descriptor.isElementOptional(it) }.forEach {
                    assertTrue("$path.${names[it]} must be required", names[it] in required)
                }
                (0 until descriptor.elementsCount).forEach {
                    check(descriptor.getElementDescriptor(it), properties.getValue(names[it]).jsonObject, "$path.${names[it]}")
                }
            }
            if (descriptor.kind.toString() == "LIST") {
                check(descriptor.getElementDescriptor(0), schema.getValue("items").jsonObject, "$path[]")
            }
        }
        check(SideboardAdviceDto.serializer().descriptor, SideboardAdviceSchema.json, "advice")
    }

    @Test
    fun `an answer inside a code block is read and a broken or foreign one is not`() {
        val good = adviceJson(pyro.ref)
        assertTrue(parser.parse("Here you go:\n```json\n$good\n```") is ParseResult.Success)
        assertTrue(parser.parse("I cannot help with that.") is ParseResult.Failure)
        assertTrue(parser.parse("""{"schemaVersion":1}""") is ParseResult.Failure)
        val broken = good.replace("\"replacements\":[", "\"replacements\":{")
        assertTrue(parser.parse(broken) is ParseResult.Failure)
    }

    private fun adviceJson(
        removeRef: String = pyro.ref,
        addName: String = "Duress",
        quantity: Int = 2,
        summary: String = "Swap an unused card for a card that fits the deck.",
        fingerprint: String = snapshot.fingerprint,
        format: String = snapshot.format.contractCode,
        schemaVersion: Int = SIDEBOARD_ADVICE_SCHEMA_VERSION,
    ) = """
        {"schemaVersion":$schemaVersion,"deckFingerprint":"$fingerprint","format":"$format",
         "summary":"$summary",
         "replacements":[{"removeCardRef":"$removeRef","addCard":{"name":"$addName"},"quantity":$quantity,
           "reason":"Their combo needs a discard spell."}],
         "assumptions":["No current tournament data."],"warnings":[],"sources":[]}
    """.trimIndent()
}

class SideboardAdviceValidatorTest {

    private val validator = SideboardAdviceValidator()
    private val snapshot = AssistantFixtures.snapshot
    private val pyro = snapshot.cards.single { it.name == "Pyroblast" }
    private val smash = snapshot.cards.single { it.name == "Smash to Smithereens" }
    private val sideBolt = snapshot.cards.single { it.section == SnapshotSection.SIDEBOARD && it.name == "Lightning Bolt" }
    private val mainBolt = snapshot.cards.single { it.section == SnapshotSection.MAINBOARD && it.name == "Lightning Bolt" }

    private val generation = SideboardAdviceGeneration(
        interaction = AIInteractionMode.MANUAL,
        createdAtMillis = 1,
        promptVersion = SideboardAdvicePromptBuilder.VERSION,
        deckFingerprint = snapshot.fingerprint,
        knowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    )

    private fun dto(
        replacements: List<ReplacementDto> = listOf(
            ReplacementDto(pyro.ref, AdviceCardPointerDto(name = "Duress"), 2, "Needs discard."),
        ),
        summary: String = "A sensible swap.",
        schemaVersion: Int = SIDEBOARD_ADVICE_SCHEMA_VERSION,
        fingerprint: String = snapshot.fingerprint,
        format: String = snapshot.format.contractCode,
    ) = SideboardAdviceDto(
        schemaVersion = schemaVersion,
        deckFingerprint = fingerprint,
        format = format,
        summary = summary,
        replacements = replacements,
        assumptions = emptyList(),
        warnings = emptyList(),
        sources = emptyList(),
    )

    private fun duress(legal: CardLegality = CardLegality.LEGAL) = CardLookup.Found(
        name = "Duress",
        oracleId = null,
        typeLine = "Sorcery",
        colorIdentity = emptySet(),
        legalities = mapOf(DeckFormat.PAUPER to legal),
        pageUrl = "https://scryfall.com/card/duress",
    )

    private fun validate(dto: SideboardAdviceDto, lookups: Map<String, CardLookup> = emptyMap()) =
        validator.validate(dto, snapshot, generation, emptyList(), SourceOrigin.NONE, lookups)

    @Test
    fun `a valid swap of an unused card for a verified card passes`() {
        val validation = validate(dto(), mapOf(CardNames.normalize("Duress") to duress()))

        assertTrue(validation.errors.isEmpty())
        val advice = validation.advice!!
        assertEquals("A sensible swap.", advice.summary)
        val swap = advice.replacements.single()
        assertEquals(pyro.ref, swap.remove.ref)
        assertEquals(2, swap.quantity)
        assertEquals(AdviceCardOrigin.EXTERNAL_VERIFIED, swap.add.origin)
        assertEquals("https://scryfall.com/card/duress", swap.add.pageUrl)
        assertTrue(validation.rejected.isEmpty())
        assertTrue(validation.warnings.isEmpty())
    }

    @Test
    fun `a card outside the deck without a lookup stays unverified and warns`() {
        val validation = validate(dto())

        val advice = validation.advice!!
        assertEquals(AdviceCardOrigin.EXTERNAL_UNVERIFIED, advice.replacements.single().add.origin)
        assertEquals(listOf(AdviceWarning.UnverifiedCards(1)), validation.warnings)
    }

    @Test
    fun `a card not found, illegal or outside the commander identity is rejected`() {
        val notFound = validate(dto(), mapOf(CardNames.normalize("Duress") to CardLookup.NotFound))
        assertTrue(notFound.advice!!.replacements.isEmpty())
        assertEquals(AdviceIssue.CardNotFound("Duress"), notFound.rejected.single().issue)

        val illegal = validate(dto(), mapOf(CardNames.normalize("Duress") to duress(CardLegality.ILLEGAL)))
        assertEquals(AdviceIssue.NotLegal("Duress"), illegal.rejected.single().issue)

        val commander = snapshot.copy(cards = snapshot.cards + SnapshotCard(
            ref = "CMD_001",
            section = SnapshotSection.COMMANDER,
            cardId = 999,
            name = "Commander",
            quantity = 1,
            typeLine = "Legendary Creature — Elf",
            colorIdentity = "G",
        ))
        val whiteCard = CardLookup.Found(
            name = "Duress", oracleId = null, typeLine = "Sorcery",
            colorIdentity = setOf(ru.nyxsed.combobreaker.core.model.MtgColor.WHITE),
            legalities = mapOf(DeckFormat.PAUPER to CardLegality.LEGAL), pageUrl = null,
        )
        val outside = validator.validate(
            dto(), commander, generation, emptyList(), SourceOrigin.NONE,
            mapOf(CardNames.normalize("Duress") to whiteCard),
        )
        assertEquals(AdviceIssue.OutsideColorIdentity("Duress"), outside.rejected.single().issue)
    }

    @Test
    fun `removed cards must be in the sideboard with enough copies`() {
        val fromMain = validate(
            dto(listOf(ReplacementDto(mainBolt.ref, AdviceCardPointerDto(name = "Duress"), 1, "Reason."))),
            mapOf(CardNames.normalize("Duress") to duress()),
        )
        assertEquals(AdviceIssue.NotInSideboard("Lightning Bolt"), fromMain.rejected.single().issue)

        val tooMany = validate(
            dto(listOf(ReplacementDto(pyro.ref, AdviceCardPointerDto(name = "Duress"), 4, "Reason."))),
            mapOf(CardNames.normalize("Duress") to duress()),
        )
        assertEquals(AdviceIssue.TooManyRemoved("Pyroblast", 4, 3), tooMany.rejected.single().issue)

        val sequential = validate(
            dto(listOf(
                ReplacementDto(pyro.ref, AdviceCardPointerDto(name = "Duress"), 2, "First."),
                ReplacementDto(pyro.ref, AdviceCardPointerDto(name = "Disenchant"), 2, "Second."),
            )),
            mapOf(CardNames.normalize("Duress") to duress()),
        )
        assertEquals(1, sequential.advice!!.replacements.size)
        assertEquals(AdviceIssue.TooManyRemoved("Pyroblast", 2, 1), sequential.rejected.single().issue)
    }

    @Test
    fun `the same card and copy limits of the deck are checked`() {
        val same = validate(dto(listOf(ReplacementDto(pyro.ref, AdviceCardPointerDto(cardRef = pyro.ref), 1, "Reason."))))
        assertEquals(AdviceIssue.SameCard("Pyroblast"), same.rejected.single().issue)

        val overLimit = validate(
            dto(listOf(ReplacementDto(pyro.ref, AdviceCardPointerDto(cardRef = mainBolt.ref), 1, "Reason."))),
        )
        assertEquals(AdviceIssue.OverCopyLimit("Lightning Bolt", 4), overLimit.rejected.single().issue)

        val sideboardCard = validate(
            dto(listOf(ReplacementDto(pyro.ref, AdviceCardPointerDto(cardRef = sideBolt.ref), 1, "Reason."))),
        )
        assertEquals(AdviceIssue.OverCopyLimit("Lightning Bolt", 4), sideboardCard.rejected.single().issue)
    }

    @Test
    fun `unclear cards, missing numbers and empty reasons are rejected`() {
        val unclear = validate(dto(listOf(ReplacementDto(pyro.ref, AdviceCardPointerDto(), 1, "Reason."))))
        assertEquals(AdviceIssue.UnclearCard, unclear.rejected.single().issue)

        val missing = validate(dto(listOf(ReplacementDto(pyro.ref, AdviceCardPointerDto(name = "Duress"), 0, "Reason."))))
        assertEquals(AdviceIssue.MissingQuantity, missing.rejected.single().issue)

        val noReason = validate(dto(listOf(ReplacementDto(pyro.ref, AdviceCardPointerDto(name = "Duress"), 1, " "))))
        assertEquals(AdviceIssue.EmptyReason, noReason.rejected.single().issue)
    }

    @Test
    fun `wrong answer version, fingerprint, format or empty summary block the whole answer`() {
        assertTrue(validate(dto(schemaVersion = 2)).errors.single() is AdviceError.UnsupportedSchemaVersion)
        assertTrue(validate(dto(fingerprint = "other")).errors.single() is AdviceError.FingerprintMismatch)
        assertTrue(validate(dto(format = "modern")).errors.single() is AdviceError.FormatMismatch)
        assertEquals(AdviceError.EmptySummary, validate(dto(summary = " ")).errors.single())
        assertTrue(validate(dto(summary = " ")).advice == null)
    }

    @Test
    fun `references in texts become card names`() {
        val validation = validate(
            dto(listOf(ReplacementDto(pyro.ref, AdviceCardPointerDto(name = "Duress"), 1, "Better than ${pyro.ref}."))),
            mapOf(CardNames.normalize("Duress") to duress()),
        )

        assertEquals("Better than Pyroblast.", validation.advice!!.replacements.single().reason)
    }
}

class SideboardAdviceUseCasesTest {

    private val snapshot = AssistantFixtures.snapshot
    private val pyro = snapshot.cards.single { it.name == "Pyroblast" }
    private val parser = SideboardAdviceParser(AiResponseParser())
    private val evaluation = EvaluateSideboardAdviceUseCase(parser, SideboardAdviceValidator())

    private fun json(fingerprint: String = snapshot.fingerprint, name: String = "Duress") = """
        {"schemaVersion":1,"deckFingerprint":"$fingerprint","format":"pauper","summary":"One swap.",
         "replacements":[{"removeCardRef":"${pyro.ref}","addCard":{"name":"$name"},"quantity":1,"reason":"Fits."}],
         "assumptions":[],"warnings":[],"sources":[{"title":"A page","url":"https://example.org/a"}]}
    """.trimIndent()

    private fun response(
        interaction: AIInteractionMode,
        text: String = json(),
        citations: List<ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource> = emptyList(),
        searchPerformed: Boolean = false,
        at: Long = 123,
    ) = SideboardAdviceResponse(
        text,
        StoredAdviceAnswer(
            interaction = interaction,
            receivedAtMillis = at,
            citations = citations,
            searchPerformed = searchPerformed,
        ),
    )

    @Test
    fun `manual sources are kept only for web research and marked as stated by an AI`() {
        val withWeb = evaluation(
            response(AIInteractionMode.MANUAL).toAnswer(),
            snapshot,
            SideboardAdviceParameters(knowledgeMode = KnowledgeMode.WEB_RESEARCH),
            emptyMap(),
        ) as SideboardAdviceEvaluation.Checked
        val withoutWeb = evaluation(
            response(AIInteractionMode.MANUAL).toAnswer(),
            snapshot,
            SideboardAdviceParameters(knowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE),
            emptyMap(),
        ) as SideboardAdviceEvaluation.Checked

        val web = checkNotNull(withWeb.validation.advice)
        val plain = checkNotNull(withoutWeb.validation.advice)
        assertEquals(SourceOrigin.STATED_BY_AI, web.sourceOrigin)
        assertEquals(listOf("https://example.org/a"), web.sources.map { it.url })
        assertEquals(SourceOrigin.NONE, plain.sourceOrigin)
        assertTrue(plain.sources.isEmpty())
        assertFalse(web.generation.usedWebResearch)
    }

    @Test
    fun `api sources come from provider citations and web search is reported`() {
        val citation = ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource(
            title = "Provider page", url = "https://example.org/b",
        )
        val answer = response(
            AIInteractionMode.API,
            citations = listOf(citation),
            searchPerformed = true,
            at = Instant.parse("2026-01-02T10:00:00Z").toEpochMilli(),
        ).toAnswer()
        val checked = evaluation(
            answer, snapshot, SideboardAdviceParameters(knowledgeMode = KnowledgeMode.WEB_RESEARCH), emptyMap(),
        ) as SideboardAdviceEvaluation.Checked

        val advice = checked.validation.advice!!
        assertEquals(SourceOrigin.PROVIDER_SEARCH, advice.sourceOrigin)
        assertEquals("2026-01-02", advice.sources.single().accessedAt)
        assertTrue(advice.generation.usedWebResearch)
        assertEquals(SideboardAdvicePromptBuilder.VERSION, advice.generation.promptVersion)
    }

    @Test
    fun `unreadable answer gives a parse error`() {
        val result = evaluation(
            response(AIInteractionMode.MANUAL, text = "not json").toAnswer(),
            snapshot,
            SideboardAdviceParameters(),
            emptyMap(),
        )

        assertTrue(result is SideboardAdviceEvaluation.Unreadable)
    }

    @Test
    fun `cards outside the deck are looked up once and verification can be retried`() = kotlinx.coroutines.test.runTest {
        val duress = CardLookup.Found(
            name = "Duress", oracleId = null, typeLine = "Sorcery", colorIdentity = emptySet(),
            legalities = mapOf(DeckFormat.PAUPER to CardLegality.LEGAL), pageUrl = null,
        )
        val catalog = FakeCardCatalog(duress)
        val verify = VerifySideboardAdviceCardsUseCase(catalog)
        val initial = (evaluation(
            response(AIInteractionMode.MANUAL).toAnswer(),
            snapshot,
            SideboardAdviceParameters(),
            emptyMap(),
        ) as SideboardAdviceEvaluation.Checked).validation
        assertEquals(listOf("Duress"), verify.pendingNames(initial, emptyMap()))

        val lookups = verify.lookUp(initial, emptyMap())
        val checked = (evaluation(
            response(AIInteractionMode.MANUAL).toAnswer(),
            snapshot,
            SideboardAdviceParameters(),
            lookups,
        ) as SideboardAdviceEvaluation.Checked).validation

        assertEquals(AdviceCardOrigin.EXTERNAL_VERIFIED, checked.advice!!.replacements.single().add.origin)
        assertTrue(verify.pendingNames(checked, lookups).isEmpty())
        assertEquals(listOf("Duress"), catalog.requests)
    }
}

/** The manual flow of the sideboard advice screen without any network. */
@OptIn(ExperimentalCoroutinesApi::class)
class SideboardAdviceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val matchups = FakeMatchupRepository()
    private val metagames = FakeMetagameRepository()
    private val savedState = SavedStateHandle(mapOf("deckId" to 1L))
    private val parser = AiResponseParser()

    @Before
    fun setUp() {
        decks.decks.value = mapOf(1L to AssistantFixtures.deck)
        decks.cards.value = mapOf(1L to AssistantFixtures.cards)
        matchups.plans.value = listOf(TestData.plan(1, deckId = 1, opponent = "Elves"))
    }

    private fun TestScope.viewModel(): SideboardAdviceViewModel {
        val jobs = testAiJobs(backgroundScope)
        val observeSnapshot = ObserveDeckSnapshotUseCase(decks)
        val evaluate = EvaluateSideboardAdviceUseCase(
            SideboardAdviceParser(parser),
            SideboardAdviceValidator(),
        )
        val verify = VerifySideboardAdviceCardsUseCase(FakeCardCatalog())
        val generate = GenerateAiAnswerUseCase(
            FakeAiSettingsRepository(), FakeApiKeyStore(), LLMProviders(emptyList()), TestData.CLOCK,
        )
        val promptBuilder = SideboardAdvicePromptBuilder(PromptBuilder())
        val runner = SideboardAdviceRunner(jobs, generate, evaluate, verify, observeSnapshot, TestData.CLOCK)
        val viewModel = SideboardAdviceViewModel(
            savedStateHandle = savedState,
            observeDeckSnapshot = observeSnapshot,
            deckRepository = decks,
            metagameRepository = metagames,
            matchupRepository = matchups,
            promptBuilder = promptBuilder,
            evaluate = evaluate,
            verifyCards = verify,
            runner = runner,
            jobs = jobs,
            observeApiTarget = ObserveApiTargetUseCase(FakeAiSettingsRepository(), FakeApiKeyStore()),
            clock = TestData.CLOCK,
        )
        viewModel.uiState.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        return viewModel
    }

    private val SideboardAdviceViewModel.state get() = uiState.value

    @Test
    fun `a manual answer is checked and shown, then the form can be opened again`() = runTest {
        val viewModel = viewModel()
        val pyro = AssistantFixtures.snapshot.cards.single { it.name == "Pyroblast" }
        val smash = AssistantFixtures.snapshot.cards.single { it.name == "Smash to Smithereens" }
        val json = """
            {"schemaVersion":1,"deckFingerprint":"${AssistantFixtures.snapshot.fingerprint}","format":"pauper",
             "summary":"Swap an extra copy.","replacements":[
               {"removeCardRef":"${pyro.ref}","addCard":{"cardRef":"${smash.ref}"},"quantity":1,"reason":"More artifact hate."}
             ],"assumptions":[],"warnings":[],"sources":[]}
        """.trimIndent()

        assertEquals(SideboardAdviceStep.FORM, viewModel.state.session.step)
        assertEquals(3, viewModel.state.sideboardSummary.unused.size)
        assertTrue(viewModel.state.prompt!!.content.contains("Elves"))
        viewModel.onFormSubmit()
        assertEquals(SideboardAdviceStep.EXCHANGE, viewModel.state.session.step)
        viewModel.onImport(json)

        assertEquals(SideboardAdviceStep.PREVIEW, viewModel.state.session.step)
        val validation = viewModel.state.validation!!
        assertTrue(validation.errors.isEmpty())
        val replacement = validation.advice!!.replacements.single()
        assertEquals(pyro.ref, replacement.remove.ref)
        assertEquals(smash.ref, replacement.add.ref)
        assertTrue(validation.rejected.isEmpty())

        viewModel.onAskAgain()

        assertEquals(SideboardAdviceStep.FORM, viewModel.state.session.step)
        assertTrue(viewModel.state.session.response == null)
    }

    @Test
    fun `a broken answer stays on the exchange step with an import error`() = runTest {
        val viewModel = viewModel()
        viewModel.onFormSubmit()

        viewModel.onImport("not an answer")

        assertEquals(SideboardAdviceStep.EXCHANGE, viewModel.state.session.step)
        assertNotNull(viewModel.state.importError)
        assertEquals(null, viewModel.state.session.response)
    }
}
