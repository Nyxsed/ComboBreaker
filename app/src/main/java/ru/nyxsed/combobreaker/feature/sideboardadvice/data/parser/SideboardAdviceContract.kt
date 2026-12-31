package ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser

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
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.SourceDto

/* The JSON contract of sideboard advice, the same for the API and the manual mode. */

const val SIDEBOARD_ADVICE_SCHEMA_VERSION = 1

@Serializable
data class SideboardAdviceDto(
    val schemaVersion: Int,
    val deckFingerprint: String,
    val format: String,
    val summary: String,
    val replacements: List<ReplacementDto>,
    val assumptions: List<String>,
    val warnings: List<String>,
    val sources: List<SourceDto>,
)

@Serializable
data class ReplacementDto(
    /** A SB_ reference of a card in the current sideboard. */
    val removeCardRef: String,
    /** A card of the deck by reference, or a card outside it by exact English name. */
    val addCard: AdviceCardPointerDto,
    val quantity: Int,
    val reason: String,
)

@Serializable
data class AdviceCardPointerDto(
    val cardRef: String? = null,
    val name: String? = null,
)

object SideboardAdviceSchema {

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

    private val source = obj(required = listOf("title", "url")) {
        put("title", string(required = true))
        put("url", string("Full https address of a page that was really used", required = true))
        put("publishedAt", optionalString("Publication date of the page, if it states one"))
        put("accessedAt", optionalString("When the page was read"))
        put("description", optionalString("What the page tells"))
    }

    private val cardPointer = obj(required = emptyList(), description = "One card of the swap") {
        put("cardRef", optionalString("For a card of our deck: its reference; otherwise null"))
        put("name", optionalString("For a card our deck does not have: its exact English name; otherwise null"))
    }

    private val replacement = obj(required = listOf("removeCardRef", "addCard", "quantity", "reason")) {
        put("removeCardRef", string("A SB_ reference of a card in the current sideboard", required = true))
        put("addCard", cardPointer)
        putJsonObject("quantity") {
            put("type", "integer")
            put("minimum", 1)
            put("description", "Copies removed and the same number added")
        }
        put("reason", string("Why the removed card is unused or weak and why the added card fits the deck", required = true))
    }

    val json: JsonObject = obj(
        required = listOf(
            "schemaVersion", "deckFingerprint", "format", "summary", "replacements",
            "assumptions", "warnings", "sources",
        ),
    ) {
        putJsonObject("schemaVersion") {
            put("type", "integer")
            put("enum", JsonArray(listOf(JsonPrimitive(SIDEBOARD_ADVICE_SCHEMA_VERSION))))
        }
        put("deckFingerprint", string("Copy of the fingerprint given in the request", required = true))
        put("format", string("Format code given in the request", required = true))
        put("summary", string("Brief verdict on the sideboard and the suggested changes", required = true))
        put(
            "replacements",
            array(replacement, "Concrete swaps for unused or rarely used sideboard cards"),
        )
        put("assumptions", array(string(), "What was assumed about the deck, metagame or matchups"))
        put("warnings", array(string(), "Limits of this advice"))
        put("sources", array(source, "Web pages really used; empty without web research"))
    }
}
