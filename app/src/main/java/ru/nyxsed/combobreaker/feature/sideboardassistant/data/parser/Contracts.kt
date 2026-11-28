package ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/*
 * The JSON contracts of the answers, the same for the API and the manual mode: the DTOs and the
 * JSON Schema describing them. A test keeps the two in step.
 */

/** Version of the plan contract. 2: a plan for each play order. */
const val PLAN_SCHEMA_VERSION = 2

/** Version of the discovery contract. */
const val DISCOVERY_SCHEMA_VERSION = 1

@Serializable
data class PlanDto(
    val schemaVersion: Int,
    val deckFingerprint: String,
    val matchup: PlanMatchupDto,
    val onThePlay: PlanVariantDto,
    val onTheDraw: PlanVariantDto,
    val notes: String = "",
    val assumptions: List<String>,
    val warnings: List<String>,
    val sources: List<SourceDto>,
)

@Serializable
data class PlanVariantDto(
    @SerialName("in") val cardsIn: List<ChangeDto>,
    @SerialName("out") val cardsOut: List<ChangeDto>,
    val gamePlan: String,
)

@Serializable
data class PlanMatchupDto(val name: String, val format: String)

@Serializable
data class ChangeDto(val cardRef: String, val quantity: Int, val reason: String)

@Serializable
data class SourceDto(
    val title: String,
    val url: String,
    val publishedAt: String? = null,
    val accessedAt: String? = null,
    val description: String? = null,
)

@Serializable
data class DiscoveryDto(
    val schemaVersion: Int,
    val deckFingerprint: String,
    val format: String,
    val candidates: List<CandidateDto>,
    val assumptions: List<String>,
    val warnings: List<String>,
)

@Serializable
data class CandidateDto(
    val name: String,
    val description: String,
    val whyPrepare: String,
    val deckReason: String,
    /** `high`, `medium` or `low`. */
    val priority: String,
    val basis: String,
    val sources: List<SourceDto>,
)

object ContractSchemas {

    private fun string(description: String? = null, required: Boolean = false) = buildJsonObject {
        put("type", "string")
        if (required) put("minLength", 1)
        description?.let { put("description", it) }
    }

    private fun optionalString(description: String) = buildJsonObject {
        putJsonArray("type") {
            add("string")
            add("null")
        }
        put("description", description)
    }

    private fun array(items: JsonObject, description: String? = null) = buildJsonObject {
        put("type", "array")
        put("items", items)
        description?.let { put("description", it) }
    }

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

    private fun version(value: Int) = buildJsonObject {
        put("type", "integer")
        put("enum", kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive(value))))
    }

    private val source = obj(required = listOf("title", "url")) {
        put("title", string(required = true))
        put("url", string("Full https address of a page that was really used", required = true))
        put("publishedAt", optionalString("Publication date of the page, if it states one"))
        put("accessedAt", optionalString("When the page was read"))
        put("description", optionalString("What the page tells"))
    }

    private val change = obj(required = listOf("cardRef", "quantity", "reason")) {
        put("cardRef", string("A reference exactly as listed for the deck", required = true))
        putJsonObject("quantity") {
            put("type", "integer")
            put("minimum", 1)
        }
        put("reason", string("Why this card and this number of copies", required = true))
    }

    private val strings = array(string())

    private fun variant(description: String) = obj(required = listOf("in", "out", "gamePlan"), description) {
        put("in", array(change, "Cards to bring in; only SB_ references"))
        put("out", array(change, "Cards to take out; only MB_ references"))
        put(
            "gamePlan",
            string("How to play the matchup in this case and how the changes alter the plan", required = true),
        )
    }

    val PLAN: JsonObject = obj(
        required = listOf(
            "schemaVersion", "deckFingerprint", "matchup", "onThePlay", "onTheDraw", "assumptions", "warnings",
            "sources",
        ),
    ) {
        put("schemaVersion", version(PLAN_SCHEMA_VERSION))
        put("deckFingerprint", string("Copy of the fingerprint given in the request", required = true))
        put(
            "matchup",
            obj(required = listOf("name", "format")) {
                put("name", string("Opponent archetype or deck", required = true))
                put("format", string("Format code given in the request", required = true))
            },
        )
        put("onThePlay", variant("The plan when we are on the play, i.e. take the first turn"))
        put("onTheDraw", variant("The plan when we are on the draw, i.e. the opponent takes the first turn"))
        put("notes", string("Anything else worth remembering; may be empty"))
        put("assumptions", array(string(), "What was assumed about the opponent or the deck"))
        put("warnings", array(string(), "Limits of this analysis"))
        put("sources", array(source, "Web pages really used; empty without web research"))
    }

    val DISCOVERY: JsonObject = obj(
        required = listOf("schemaVersion", "deckFingerprint", "format", "candidates", "assumptions", "warnings"),
    ) {
        put("schemaVersion", version(DISCOVERY_SCHEMA_VERSION))
        put("deckFingerprint", string("Copy of the fingerprint given in the request", required = true))
        put("format", string("Format code given in the request", required = true))
        put(
            "candidates",
            array(
                obj(
                    required = listOf(
                        "name", "description", "whyPrepare", "deckReason", "priority", "basis", "sources",
                    ),
                ) {
                    put("name", string("Archetype name", required = true))
                    put("description", string("Its strategy, briefly", required = true))
                    put("whyPrepare", string("Why preparing for it is worthwhile", required = true))
                    put("deckReason", string("What in our deck makes the matchup matter", required = true))
                    putJsonObject("priority") {
                        put("type", "string")
                        putJsonArray("enum") {
                            add("high")
                            add("medium")
                            add("low")
                        }
                        put("description", "Usefulness of preparing, not a share of the metagame")
                    }
                    put("basis", string("What this rests on: general knowledge or named sources", required = true))
                    put("sources", array(source))
                },
            ),
        )
        put("assumptions", strings)
        put("warnings", strings)
    }
}
