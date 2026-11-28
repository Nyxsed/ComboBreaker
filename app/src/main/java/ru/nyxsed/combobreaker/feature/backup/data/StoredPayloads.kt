package ru.nyxsed.combobreaker.feature.backup.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * The JSON that analyses and AI matchups are stored as. It mentions cards and decks by their
 * local ids, which are different after an import. It is rewritten as a tree, so fields added to
 * it later are kept.
 */
object StoredPayloads {

    private const val CARD_ID = "cardId"
    private const val DECK_ID = "deckId"
    private const val FINGERPRINT = "deckFingerprint"

    /** The ids of all cards a payload mentions; none for a text that is not JSON. */
    fun cardIds(payload: String): Set<Long> {
        val found = mutableSetOf<Long>()
        fun visit(element: JsonElement) {
            when (element) {
                is JsonObject -> element.forEach { (key, value) ->
                    if (key == CARD_ID) (value as? JsonPrimitive)?.longOrNull?.let(found::add) else visit(value)
                }
                is JsonArray -> element.forEach(::visit)
                else -> Unit
            }
        }
        parse(payload)?.let(::visit)
        return found
    }

    /**
     * @param cards the new id for each old one; an id without one becomes 0, so that it can
     *   never point at some other card.
     * @param fingerprints the new version of the deck for the old one: only what was made for
     *   the deck as the file has it counts as made for the deck as imported.
     * @return the payload with the new ids; a text that is not JSON is returned as it is.
     */
    fun remap(
        payload: String,
        cards: Map<Long, Long>,
        deckId: Long,
        fingerprints: Pair<String, String>,
    ): String {
        fun visit(element: JsonElement): JsonElement = when (element) {
            is JsonObject -> JsonObject(
                element.mapValues { (key, value) ->
                    val number = (value as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
                    when {
                        key == CARD_ID && number != null -> JsonPrimitive(cards[number] ?: 0)
                        key == DECK_ID && number != null -> JsonPrimitive(deckId)
                        key == FINGERPRINT && (value as? JsonPrimitive)?.contentOrNull == fingerprints.first ->
                            JsonPrimitive(fingerprints.second)
                        else -> visit(value)
                    }
                },
            )
            is JsonArray -> JsonArray(element.map(::visit))
            else -> element
        }
        val tree = parse(payload) ?: return payload
        return Json.encodeToString(JsonElement.serializer(), visit(tree))
    }

    private fun parse(payload: String): JsonElement? = try {
        Json.parseToJsonElement(payload)
    } catch (_: SerializationException) {
        null
    }
}
