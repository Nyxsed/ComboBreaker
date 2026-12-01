package ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidatePriority
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DiscoveryResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupCandidate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PlanVariant
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RecommendedChange
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import javax.inject.Inject

/** Why an answer cannot be used. */
sealed interface ParseError {
    data object EmptyResponse : ParseError

    /** There is no JSON object at all: ordinary text is never turned into a plan. */
    data object NoJson : ParseError

    /**
     * Something looks like JSON but is not valid, e.g. it was cut off.
     *
     * @param fragment the text around the place where reading failed, when it is known.
     */
    data class InvalidJson(val details: String, val fragment: String? = null) : ParseError

    /** Valid JSON that does not follow the contract. */
    data class ContractViolation(val violations: List<SchemaViolation>) : ParseError
}

sealed interface ParseResult<out T> {
    data class Success<T>(val value: T) : ParseResult<T>
    data class Failure(val error: ParseError) : ParseResult<Nothing>
}

/**
 * Turns the text of an AI answer into a result. The JSON object may be the whole answer, stand
 * in a Markdown code fence or among other text. Nothing outside the object is interpreted, and
 * the object has to follow the contract's JSON Schema.
 */
class AiResponseParser @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }

    fun parsePlan(response: String): ParseResult<SideboardRecommendationDraft> =
        parse(response, ContractSchemas.PLAN, marker = "onThePlay") { element ->
            val dto = json.decodeFromJsonElement<PlanDto>(element)
            SideboardRecommendationDraft(
                schemaVersion = dto.schemaVersion,
                deckFingerprint = dto.deckFingerprint.trim(),
                matchupName = dto.matchup.name.trim(),
                format = dto.matchup.format.trim(),
                onThePlay = dto.onThePlay.toModel(),
                onTheDraw = dto.onTheDraw.toModel(),
                notes = dto.notes.trim(),
                assumptions = dto.assumptions.clean(),
                warnings = dto.warnings.clean(),
                sources = dto.sources.map { it.toModel() },
            )
        }

    fun parseDiscovery(response: String): ParseResult<DiscoveryResult> =
        parse(response, ContractSchemas.DISCOVERY, marker = "candidates") { element ->
            val dto = json.decodeFromJsonElement<DiscoveryDto>(element)
            DiscoveryResult(
                schemaVersion = dto.schemaVersion,
                deckFingerprint = dto.deckFingerprint.trim(),
                format = dto.format.trim(),
                candidates = dto.candidates.map { candidate ->
                    MatchupCandidate(
                        name = candidate.name.trim(),
                        description = candidate.description.trim(),
                        whyPrepare = candidate.whyPrepare.trim(),
                        deckReason = candidate.deckReason.trim(),
                        // The schema allows exactly these values.
                        priority = CandidatePriority.valueOf(candidate.priority.uppercase()),
                        basis = candidate.basis.trim(),
                        sources = candidate.sources.map { it.toModel() },
                    )
                },
                assumptions = dto.assumptions.clean(),
                warnings = dto.warnings.clean(),
            )
        }

    private fun PlanVariantDto.toModel() = PlanVariant(
        cardsIn = cardsIn.map { it.toModel() },
        cardsOut = cardsOut.map { it.toModel() },
        gamePlan = gamePlan.trim(),
    )

    private fun ChangeDto.toModel() = RecommendedChange(cardRef.trim(), quantity, reason.trim())

    private fun SourceDto.toModel() = ResearchSource(
        title = title.trim(),
        url = url.trim(),
        publishedAt = publishedAt?.trim()?.ifEmpty { null },
        accessedAt = accessedAt?.trim()?.ifEmpty { null },
        description = description?.trim()?.ifEmpty { null },
    )

    private fun List<String>.clean() = map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * The contract's object found in [response] and checked against [schema], turned into a value
     * by [map]. Also used by other contracts of the app.
     *
     * @param marker a property that tells the contract's object from other objects.
     */
    fun <T> parse(
        response: String,
        schema: JsonObject,
        marker: String,
        map: (JsonElement) -> T,
    ): ParseResult<T> {
        if (response.isBlank()) return ParseResult.Failure(ParseError.EmptyResponse)
        val element = when (val found = findObject(response, marker)) {
            is Found.Object -> found.value
            is Found.Broken -> return ParseResult.Failure(ParseError.InvalidJson(found.details, found.fragment))
            Found.Nothing -> return ParseResult.Failure(ParseError.NoJson)
        }
        val cleaned = JsonSchema.withoutOptionalNulls(element, schema)
        val violations = JsonSchema.validate(cleaned, schema)
        if (violations.isNotEmpty()) return ParseResult.Failure(ParseError.ContractViolation(violations))
        return try {
            ParseResult.Success(map(cleaned))
        } catch (e: SerializationException) {
            ParseResult.Failure(ParseError.InvalidJson(e.message.orEmpty()))
        } catch (e: IllegalArgumentException) {
            // E.g. a number too large for the field.
            ParseResult.Failure(ParseError.InvalidJson(e.message.orEmpty()))
        }
    }

    private sealed interface Found {
        data class Object(val value: JsonObject) : Found
        data class Broken(val details: String, val fragment: String? = null) : Found
        data object Nothing : Found
    }

    /**
     * The contract's object among everything in braces: the first valid object with the [marker]
     * property, otherwise the first valid object (so that its violations can be explained).
     * Braces in prose, e.g. mana symbols like `{G}`, are not objects and are skipped.
     */
    private fun findObject(text: String, marker: String): Found {
        var first: JsonObject? = null
        var broken: Found.Broken? = null
        var start = text.indexOf('{')
        while (start >= 0) {
            val end = closingBrace(text, start)
            if (end == null) {
                if (looksLikeObject(text, start)) broken = broken ?: Found.Broken("The object is not closed")
                start = text.indexOf('{', start + 1)
                continue
            }
            val candidate = text.substring(start, end + 1)
            val parsed = try {
                json.parseToJsonElement(candidate) as? JsonObject
            } catch (e: SerializationException) {
                if (looksLikeObject(text, start)) {
                    val message = e.message.orEmpty()
                    broken = broken ?: Found.Broken(message.lineSequence().first(), fragment(candidate, message))
                }
                null
            }
            if (parsed != null) {
                if (marker in parsed) return Found.Object(parsed)
                if (first == null && parsed.isNotEmpty()) first = parsed
                start = text.indexOf('{', end + 1)
            } else {
                start = text.indexOf('{', start + 1)
            }
        }
        // A broken outer object may contain valid inner ones: the break is what has to be told.
        return when {
            broken != null -> broken
            first != null -> Found.Object(first)
            else -> Found.Nothing
        }
    }

    /**
     * The text of [candidate] around the offset that the kotlinx.serialization [message] names,
     * on one line, or null when the message names none.
     */
    private fun fragment(candidate: String, message: String): String? {
        val offset = OFFSET.find(message)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val at = offset.coerceIn(0, candidate.length)
        val from = (at - FRAGMENT_BEFORE).coerceAtLeast(0)
        val to = (at + FRAGMENT_AFTER).coerceAtMost(candidate.length)
        val text = candidate.substring(from, to).replace(WHITESPACE, " ").trim()
        return text.ifEmpty { null }?.let {
            (if (from > 0) "…" else "") + it + (if (to < candidate.length) "…" else "")
        }
    }

    /** `{` followed by a quoted property name: meant as JSON. */
    private fun looksLikeObject(text: String, start: Int): Boolean =
        text.substring(start + 1).trimStart().startsWith("\"")

    /** The brace closing the one at [start]; braces inside strings do not count. */
    private fun closingBrace(text: String, start: Int): Int? {
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until text.length) {
            val character = text[index]
            when {
                escaped -> escaped = false
                inString && character == '\\' -> escaped = true
                character == '"' -> inString = !inString
                inString -> Unit
                character == '{' -> depth++
                character == '}' -> if (--depth == 0) return index
            }
        }
        return null
    }

    private companion object {
        val OFFSET = Regex("""at offset (\d+)""")
        val WHITESPACE = Regex("""\s+""")
        const val FRAGMENT_BEFORE = 60
        const val FRAGMENT_AFTER = 30
    }
}
