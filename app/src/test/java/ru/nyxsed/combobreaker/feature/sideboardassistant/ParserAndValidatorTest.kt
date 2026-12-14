package ru.nyxsed.combobreaker.feature.sideboardassistant

import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.PlayOrder.ON_THE_DRAW
import ru.nyxsed.combobreaker.core.model.PlayOrder.ON_THE_PLAY
import ru.nyxsed.combobreaker.feature.sideboardassistant.AssistantFixtures.discoveryJson
import ru.nyxsed.combobreaker.feature.sideboardassistant.AssistantFixtures.planJson
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ContractSchemas
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.DiscoveryDto
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.JsonSchema
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.PlanDto
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.SchemaViolation.Problem
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanValidation
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanWarning
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidatePriority
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory

class ParserAndValidatorTest {

    private val parser = AiResponseParser()
    private val validator = SideboardRecommendationValidator()

    private fun plan(text: String) = (parser.parsePlan(text) as ParseResult.Success).value

    private fun error(text: String) = (parser.parsePlan(text) as ParseResult.Failure).error

    private fun validate(
        json: String,
        parameters: RequestParameters = RequestParameters(opponentName = "Mono Blue"),
    ): PlanValidation = validator.validate(plan(json), AssistantFixtures.request(parameters))

    private fun change(ref: String, quantity: Int, reason: String = "Because") =
        """{"cardRef":"$ref","quantity":$quantity,"reason":"$reason"}"""

    // --- Parsing -------------------------------------------------------------------------------

    @Test
    fun `plain JSON, a code fence and text around it are all read`() {
        val json = planJson()
        listOf(
            json,
            "```json\n$json\n```",
            "```\n$json\n```",
            "Sure! Here is the plan, keep {R} open:\n\n```json\n$json\n```\nGood luck with {G} decks!",
            "Plan: $json Done.",
        ).forEach { answer ->
            val draft = plan(answer)
            assertEquals("Mono Blue", draft.matchupName)
            assertEquals(listOf("SB_002" to 2), draft.onThePlay.cardsIn.map { it.cardRef to it.quantity })
            assertEquals("Hold {R} up for their key spell.", draft.onThePlay.gamePlan)
            assertEquals(listOf("SB_003" to 1), draft.onTheDraw.cardsIn.map { it.cardRef to it.quantity })
        }
    }

    @Test
    fun `the contract object is chosen among other JSON objects and braces in strings are ignored`() {
        val answer = """Example of a change: {"cardRef":"SB_001"}. The answer: """ +
            planJson(gamePlan = "A } brace and a { brace \\\" quoted")

        assertEquals("A } brace and a { brace \" quoted", plan(answer).onThePlay.gamePlan)
    }

    @Test
    fun `ordinary text is never turned into a plan`() {
        assertEquals(ParseError.EmptyResponse, error("  "))
        assertEquals(ParseError.NoJson, error("Bring in 2 Pyroblast and take out 2 Lava Spike."))
        assertEquals(ParseError.NoJson, error("Pay {G}{G}, then {T}."))
    }

    @Test
    fun `broken or cut off JSON is told apart`() {
        assertTrue(error(planJson().dropLast(20)) is ParseError.InvalidJson)
        assertTrue(error("""{"schemaVersion":1,,}""") is ParseError.InvalidJson)
    }

    @Test
    fun `broken JSON names the text around the place where it broke`() {
        // An array closed with a brace, as an AI once answered.
        val broken = planJson().replace("\"gamePlan\"", "\"tags\": [\"a\",\n  \"b\"\n }, \"gamePlan\"")

        val error = error(broken) as ParseError.InvalidJson

        val fragment = error.fragment
        assertTrue(fragment != null && "\"b\" }" in fragment && '\n' !in fragment)
    }

    private fun violations(text: String) =
        (error(text) as ParseError.ContractViolation).violations.map { it.path to it.problem }

    @Test
    fun `the contract is checked field by field`() {
        assertTrue(
            ("$.onTheDraw" to Problem.MISSING) in violations(planJson().replace("\"onTheDraw\"", "\"draw\"")),
        )
        // A quantity must be a whole positive number, not text.
        listOf("2.5" to Problem.WRONG_TYPE, "\"2\"" to Problem.WRONG_TYPE, "0" to Problem.TOO_SMALL, "-1" to Problem.TOO_SMALL)
            .forEach { (value, problem) ->
                val json = planJson(cardsIn = """{"cardRef":"SB_002","quantity":$value,"reason":"r"}""")
                assertEquals(value, listOf("$.onThePlay.in[0].quantity" to problem), violations(json))
            }
        assertEquals(
            listOf("$.onThePlay.in[0].reason" to Problem.TOO_SHORT),
            violations(planJson(cardsIn = change("SB_002", 1, reason = " "))),
        )
        assertEquals(listOf("$.matchup.name" to Problem.TOO_SHORT), violations(planJson(name = "")))
        assertEquals(
            listOf("$.schemaVersion" to Problem.NOT_ALLOWED_VALUE),
            violations(planJson().replace("\"schemaVersion\":2", "\"schemaVersion\":1")),
        )
    }

    /** A strict JSON Schema mode lets a model write `null` for a property that is not required. */
    @Test
    fun `null in an optional field is read as the field left out`() {
        val json = planJson().replaceFirst("{", """{"notes":null,""")

        assertEquals("", plan(json).notes)
        // A required field is still not allowed to be null.
        assertEquals(
            listOf("$.matchup.name" to Problem.WRONG_TYPE),
            violations(planJson().replace("\"name\":\"Mono Blue\"", "\"name\":null")),
        )
    }

    @Test
    fun `a discovery answer is read with its priorities and sources`() {
        val result = (parser.parseDiscovery("```json\n${discoveryJson()}\n```") as ParseResult.Success).value

        assertEquals(listOf("Mono Blue Faeries", "Elves"), result.candidates.map { it.name })
        assertEquals(listOf(CandidatePriority.HIGH, CandidatePriority.LOW), result.candidates.map { it.priority })
        assertEquals("2026-01-02", result.candidates[1].sources.single().publishedAt)
        assertEquals(listOf("No tournament data"), result.warnings)
        // A plan is not a discovery and the other way round.
        assertTrue(parser.parseDiscovery(planJson()) is ParseResult.Failure)
        assertTrue(parser.parsePlan(discoveryJson()) is ParseResult.Failure)
    }

    /** The schema and the DTOs are written separately: this keeps them in step. */
    @Test
    fun `the schemas describe exactly the fields of the DTOs and use only supported keywords`() {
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
        check(PlanDto.serializer().descriptor, ContractSchemas.PLAN, "plan")
        check(DiscoveryDto.serializer().descriptor, ContractSchemas.DISCOVERY, "discovery")
        assertTrue(ContractSchemas.PLAN.getValue("required").jsonArray.isNotEmpty())
    }

    // --- Validation ----------------------------------------------------------------------------

    @Test
    fun `a correct plan is valid and its cards are resolved`() {
        val validation = validate(planJson())

        assertTrue(validation.errors.toString(), validation.isValid)
        assertEquals(
            listOf(
                "ON_THE_PLAY IN 2 Pyroblast",
                "ON_THE_PLAY OUT 2 Lava Spike",
                "ON_THE_DRAW IN 1 Smash to Smithereens",
                "ON_THE_DRAW OUT 1 Lava Spike",
            ),
            validation.changes.map {
                "${it.playOrder} ${if (it.isIn) "IN" else "OUT"} ${it.quantity} ${it.card.name}"
            },
        )
        assertTrue(validation.warnings.isEmpty())
    }

    @Test
    fun `IN takes only sideboard cards and OUT only main deck cards`() {
        val wrongIn = validate(planJson(cardsIn = change("MB_001", 1)))
        assertEquals(
            listOf(PlanError.WrongSection(ON_THE_PLAY, "MB_001", true, "Lava Spike", SnapshotSection.MAINBOARD)),
            wrongIn.errors,
        )
        val wrongOut = validate(planJson(cardsOut = change("SB_002", 1)))
        assertEquals(
            listOf(PlanError.WrongSection(ON_THE_PLAY, "SB_002", false, "Pyroblast", SnapshotSection.SIDEBOARD)),
            wrongOut.errors,
        )
    }

    @Test
    fun `unknown references are refused and never replaced by a similar card`() {
        val validation = validate(planJson(cardsIn = "${change("SB_099", 1)},${change("Pyroblast", 1)}"))

        assertEquals(
            listOf(PlanError.UnknownCard(ON_THE_PLAY, "SB_099", true), PlanError.UnknownCard(ON_THE_PLAY, "Pyroblast", true)),
            validation.errors,
        )
        assertTrue(validation.changes(ON_THE_PLAY).none { it.isIn })
    }

    @Test
    fun `quantities cannot exceed the copies of the section`() {
        // The card has 4 copies in the main deck but 1 in the sideboard.
        val validation = validate(planJson(cardsIn = change("SB_001", 2), cardsOut = change("MB_002", 5)))

        assertEquals(
            listOf(
                PlanError.TooManyCopies(ON_THE_PLAY, "SB_001", true, "Lightning Bolt", 2, 1),
                PlanError.TooManyCopies(ON_THE_PLAY, "MB_002", false, "Lightning Bolt", 5, 4),
            ),
            validation.errors,
        )
    }

    @Test
    fun `non-positive quantities are refused also when they come around the schema`() {
        val draft = plan(planJson()).let { draft ->
            val play = draft.onThePlay
            draft.copy(onThePlay = play.copy(cardsIn = listOf(play.cardsIn.single().copy(quantity = 0))))
        }

        val errors = validator.validate(draft, AssistantFixtures.request()).errors

        assertEquals(listOf(PlanError.NonPositiveQuantity(ON_THE_PLAY, "SB_002", true, 0)), errors)
    }

    @Test
    fun `a reference listed twice and a missing reason are errors`() {
        val validation = validate(planJson(cardsIn = "${change("SB_002", 1)},${change("SB_002", 1)}"))
        assertEquals(listOf(PlanError.DuplicateCard(ON_THE_PLAY, "SB_002", true)), validation.errors)

        val draft = plan(planJson()).let { draft ->
            val draw = draft.onTheDraw
            draft.copy(onTheDraw = draw.copy(cardsOut = listOf(draw.cardsOut.single().copy(reason = ""))))
        }
        assertEquals(
            listOf(PlanError.MissingReason(ON_THE_DRAW, "MB_001", false)),
            validator.validate(draft, AssistantFixtures.request()).errors,
        )
    }

    @Test
    fun `an answer for another version of the deck is refused`() {
        val validation = validate(planJson(fingerprint = "older"))

        assertEquals(
            listOf(PlanError.FingerprintMismatch(AssistantFixtures.snapshot.fingerprint, "older")),
            validation.errors,
        )
    }

    @Test
    fun `the format has to agree, however it is spelled`() {
        assertTrue(validate(planJson(format = "Pauper")).isValid)
        assertEquals(listOf(PlanError.FormatMismatch("pauper", "modern")), validate(planJson(format = "modern")).errors)
    }

    @Test
    fun `unequal IN and OUT and a small main deck are only warnings`() {
        val validation = validate(planJson(cardsOut = change("MB_001", 4)))

        assertTrue(validation.isValid)
        assertEquals(
            listOf(PlanWarning.Unbalanced(ON_THE_PLAY, 2, 4), PlanWarning.MainDeckBelowMinimum(ON_THE_PLAY, 58, 60)),
            validation.warnings,
        )
    }

    @Test
    fun `a plan without changes is a warning about its play order only`() {
        assertEquals(
            listOf(PlanWarning.NoChanges(ON_THE_DRAW)),
            validate(planJson(drawIn = "", drawOut = "")).warnings,
        )
    }

    @Test
    fun `an empty game plan of either play order is an error`() {
        val draft = plan(planJson()).let { it.copy(onTheDraw = it.onTheDraw.copy(gamePlan = " ")) }

        val errors = validator.validate(draft, AssistantFixtures.request()).errors

        assertEquals(listOf(PlanError.EmptyGamePlan(ON_THE_DRAW)), errors)
    }

    @Test
    fun `commander and unknown formats are warned about`() {
        fun warnings(format: DeckFormat): List<PlanWarning> {
            val snapshot = DeckSnapshotFactory.create(AssistantFixtures.deck.copy(format = format), AssistantFixtures.cards)
            val draft = plan(planJson(fingerprint = snapshot.fingerprint, format = format.name))
            return validator.validate(draft, DeckSnapshotFactory.request(snapshot, RequestParameters(opponentName = "X")))
                .warnings
        }

        assertEquals(listOf(PlanWarning.CommanderWithoutSideboard), warnings(DeckFormat.COMMANDER))
        assertEquals(listOf(PlanWarning.UnknownFormatRules(DeckFormat.GLADIATOR)), warnings(DeckFormat.GLADIATOR))
    }

    @Test
    fun `percentages without sources and a card on both sides are warned about`() {
        val validation = validate(
            planJson(cardsIn = change("SB_001", 1), cardsOut = change("MB_002", 1), gamePlan = "They are 35% of the meta."),
        )

        assertEquals(
            listOf(PlanWarning.SameCardInAndOut(ON_THE_PLAY, "Lightning Bolt"), PlanWarning.UnverifiedPercentages),
            validation.warnings,
        )
    }

    @Test
    fun `taking out a protected card is a warning`() {
        val cards = AssistantFixtures.cards.map {
            if (it.card.name == "Lava Spike" && it.board == DeckBoard.MAIN) it.copy(isProtected = true) else it
        }
        val snapshot = DeckSnapshotFactory.create(AssistantFixtures.deck, cards)
        val draft = plan(planJson(fingerprint = snapshot.fingerprint))

        val validation = validator.validate(draft, DeckSnapshotFactory.request(snapshot, RequestParameters(opponentName = "Mono Blue")))

        assertTrue(validation.isValid)
        assertEquals(
            listOf(
                PlanWarning.ProtectedCardRemoved(ON_THE_PLAY, "Lava Spike", 2),
                PlanWarning.ProtectedCardRemoved(ON_THE_DRAW, "Lava Spike", 1),
            ),
            validation.warnings,
        )
    }

    @Test
    fun `a discovery answer is checked against the request`() {
        val result = (parser.parseDiscovery(discoveryJson("older")) as ParseResult.Success).value

        val errors = validator.validate(result, AssistantFixtures.request())

        assertEquals(listOf(PlanError.FingerprintMismatch(AssistantFixtures.snapshot.fingerprint, "older")), errors)
        assertEquals(
            listOf(PlanError.NoCandidates),
            validator.validate(result.copy(candidates = emptyList(), deckFingerprint = AssistantFixtures.snapshot.fingerprint), AssistantFixtures.request()),
        )
    }
}
