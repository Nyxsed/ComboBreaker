package ru.nyxsed.combobreaker.feature.deckcoach.data.parser

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RequestedSideboards
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.SourceDto

/*
 * The JSON contract of the general deck analysis, the same for the API and the manual mode: the
 * DTOs and the JSON Schema describing them. A test keeps the two in step.
 */

const val DECK_ANALYSIS_SCHEMA_VERSION = 2

@Serializable
data class DeckAnalysisDto(
    val schemaVersion: Int,
    val deckFingerprint: String,
    val format: String,
    val summary: String,
    val archetype: ArchetypeDto,
    val gamePlan: GamePlanDto,
    val winConditions: List<WinConditionDto>,
    val keyCards: List<KeyCardDto>,
    val openingHands: HandGuidelinesDto,
    val goodHands: List<GoodHandDto>,
    val badHands: List<BadHandDto>,
    val mulligan: MulliganDto,
    val mainboardSuggestions: List<SuggestionDto>,
    /** Asked for only where the format has a sideboard. */
    val openSideboard: ProposedSideboardDto? = null,
    /** Asked for only where there is a local metagame too. */
    val localSideboard: ProposedSideboardDto? = null,
    val notes: List<String>,
    val assumptions: List<String>,
    val warnings: List<String>,
    val sources: List<SourceDto>,
)

@Serializable
data class ArchetypeDto(val name: String, val isCertain: Boolean)

@Serializable
data class GamePlanDto(val overview: String, val stages: List<StageDto>)

@Serializable
data class StageDto(val title: String, val text: String)

@Serializable
data class WinConditionDto(val title: String, val description: String, val cardRefs: List<String>)

@Serializable
data class KeyCardDto(val cardRef: String, val role: String, val importance: String, val usage: String)

@Serializable
data class HandGuidelinesDto(val landCount: String, val principles: List<String>)

@Serializable
data class GoodHandDto(
    val cardRefs: List<String>,
    val explanation: String,
    val firstTurns: String,
    val keepReason: String,
)

@Serializable
data class BadHandDto(val cardRefs: List<String>, val problem: String, val keepIf: String)

@Serializable
data class MulliganDto(
    val keep: List<String>,
    val mulligan: List<String>,
    val valuableCardRefs: List<String>,
    val riskyKeeps: List<String>,
)

/** A card of the deck by [cardRef], or a card from outside it by [name]. */
@Serializable
data class CardPointerDto(val cardRef: String? = null, val name: String? = null)

@Serializable
data class SuggestionDto(
    val type: String,
    val card: CardPointerDto,
    val quantity: Int? = null,
    val reason: String,
    val tradeoffs: String,
    /** What goes out for an added card; empty for the other types. */
    val replaces: List<ReplacedCardDto> = emptyList(),
)

@Serializable
data class ReplacedCardDto(val cardRef: String, val quantity: Int)

@Serializable
data class ProposedSideboardDto(val overview: String, val cards: List<ProposedCardDto>)

@Serializable
data class ProposedCardDto(val card: CardPointerDto, val quantity: Int, val reason: String)

object DeckAnalysisSchema {

    val MAINBOARD_TYPES = listOf("add", "increase", "decrease", "cut")

    private fun string(description: String? = null, required: Boolean = false) = buildJsonObject {
        put("type", "string")
        if (required) put("minLength", 1)
        description?.let { put("description", it) }
    }

    /** [type] or `null`. */
    private fun optional(type: String, description: String) = buildJsonObject {
        putJsonArray("type") {
            add(type)
            add("null")
        }
        put("description", description)
    }

    private fun array(items: JsonObject, description: String? = null) = buildJsonObject {
        put("type", "array")
        put("items", items)
        description?.let { put("description", it) }
    }

    private fun strings(description: String? = null) = array(string(), description)

    private fun obj(
        required: List<String>,
        description: String? = null,
        properties: JsonObjectBuilder.() -> Unit,
    ) = buildJsonObject {
        put("type", "object")
        description?.let { put("description", it) }
        putJsonObject("properties", properties)
        putJsonArray("required") { required.forEach { add(it) } }
    }

    private fun positive(description: String) = buildJsonObject {
        put("type", "integer")
        put("minimum", 1)
        put("description", description)
    }

    private val source = obj(required = listOf("title", "url")) {
        put("title", string(required = true))
        put("url", string("Full https address of a page that was really used", required = true))
        put("publishedAt", optional("string", "Publication date of the page, if it states one"))
        put("accessedAt", optional("string", "When the page was read"))
        put("description", optional("string", "What the page tells"))
    }

    private fun pointer(description: String) = obj(required = emptyList(), description = description) {
        put("cardRef", optional("string", "For a card of our deck: its reference; otherwise null"))
        put("name", optional("string", "For a card our deck does not have: its exact English name; otherwise null"))
    }

    private val suggestion = obj(required = listOf("type", "card", "reason", "tradeoffs", "replaces")) {
        putJsonObject("type") {
            put("type", "string")
            put("enum", JsonArray(MAINBOARD_TYPES.map(::JsonPrimitive)))
        }
        put("card", pointer("The card the idea is about"))
        put("quantity", optional("integer", "How many copies, a positive number"))
        put("reason", string("What problem this may solve", required = true))
        put("tradeoffs", string("What is lost or risked"))
        put(
            "replaces",
            array(
                obj(required = listOf("cardRef", "quantity")) {
                    put("cardRef", string("A MB_ reference", required = true))
                    put("quantity", positive("Copies taken out"))
                },
                "For add and increase: what goes out, with copies adding up to quantity; otherwise empty",
            ),
        )
    }

    private fun sideboard(description: String) = obj(
        required = listOf("overview", "cards"),
        description = description,
    ) {
        put("overview", string("Which decks it prepares for and why", required = true))
        put(
            "cards",
            array(
                obj(required = listOf("card", "quantity", "reason")) {
                    put("card", pointer("A card of our main deck, or one from outside the list"))
                    put("quantity", positive("Copies in this sideboard"))
                    put("reason", string("What the card is there for", required = true))
                },
                "Every card of the sideboard, each listed once",
            ),
        )
    }

    private val refs = array(string(required = true), "References exactly as listed for our deck")

    private val hand = array(string(required = true), "Exactly 7 MB_ references; repeat one for each copy")

    /** The schema of an answer: it has only the sideboards that are asked for. */
    fun of(sideboards: RequestedSideboards): JsonObject = obj(
        required = listOfNotNull(
            "schemaVersion", "deckFingerprint", "format", "summary", "archetype", "gamePlan", "winConditions",
            "keyCards", "openingHands", "goodHands", "badHands", "mulligan", "mainboardSuggestions",
            "openSideboard".takeIf { sideboards.open }, "localSideboard".takeIf { sideboards.local },
            "notes", "assumptions", "warnings", "sources",
        ),
    ) {
        putJsonObject("schemaVersion") {
            put("type", "integer")
            put("enum", JsonArray(listOf(JsonPrimitive(DECK_ANALYSIS_SCHEMA_VERSION))))
        }
        put("deckFingerprint", string("Copy of the fingerprint given in the request", required = true))
        put("format", string("Format code given in the request", required = true))
        put("summary", string("2 to 4 sentences: archetype, main mechanic, character, ways to win", required = true))
        put(
            "archetype",
            obj(required = listOf("name", "isCertain")) {
                put("name", string(required = true))
                putJsonObject("isCertain") {
                    put("type", "boolean")
                    put("description", "false if the classification is not certain")
                }
            },
        )
        put(
            "gamePlan",
            obj(required = listOf("overview", "stages")) {
                put("overview", string("The general plan, independent of the opponent", required = true))
                put(
                    "stages",
                    array(
                        obj(required = listOf("title", "text")) {
                            put("title", string(required = true))
                            put("text", string(required = true))
                        },
                        "Stages of a game that fit this deck, e.g. early, middle, late; may be empty",
                    ),
                )
            },
        )
        put(
            "winConditions",
            array(
                obj(required = listOf("title", "description", "cardRefs")) {
                    put("title", string(required = true))
                    put("description", string(required = true))
                    put("cardRefs", refs)
                },
            ),
        )
        put(
            "keyCards",
            array(
                obj(required = listOf("cardRef", "role", "importance", "usage")) {
                    put("cardRef", string(required = true))
                    put("role", string(required = true))
                    put("importance", string("Why the card matters", required = true))
                    put("usage", string("How to use it"))
                },
            ),
        )
        put(
            "openingHands",
            obj(required = listOf("landCount", "principles")) {
                put("landCount", string("How many lands a hand usually needs, and why", required = true))
                put("principles", strings("What makes a hand good or risky, whoever the opponent is"))
            },
        )
        put(
            "goodHands",
            array(
                obj(required = listOf("cardRefs", "explanation", "firstTurns", "keepReason")) {
                    put("cardRefs", hand)
                    put("explanation", string(required = true))
                    put("firstTurns", string("A possible sequence of the first turns", required = true))
                    put("keepReason", string(required = true))
                },
                "3 to 5 examples",
            ),
        )
        put(
            "badHands",
            array(
                obj(required = listOf("cardRefs", "problem", "keepIf")) {
                    put("cardRefs", hand)
                    put("problem", string("Why the hand may be bad", required = true))
                    put("keepIf", string("When it may be kept after all; may be empty"))
                },
            ),
        )
        put(
            "mulligan",
            obj(required = listOf("keep", "mulligan", "valuableCardRefs", "riskyKeeps")) {
                put("keep", strings("Hands usually kept"))
                put("mulligan", strings("Hands usually sent back"))
                put("valuableCardRefs", refs)
                put("riskyKeeps", strings("When a riskier hand is acceptable"))
            },
        )
        put("mainboardSuggestions", array(suggestion))
        if (sideboards.open) {
            put("openSideboard", sideboard("A whole sideboard for an open metagame"))
        }
        if (sideboards.local) {
            put("localSideboard", sideboard("A whole sideboard against the local metagame"))
        }
        put("notes", strings("Further advice; may be empty"))
        put("assumptions", strings("What was assumed"))
        put("warnings", strings("Limits of this analysis"))
        put("sources", array(source, "Web pages really used; empty without web research"))
    }
}
