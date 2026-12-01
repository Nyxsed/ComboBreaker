package ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.TokenUsage
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult

/**
 * DeepSeek's Messages API in the Anthropic format (`POST /anthropic/v1/messages`), as described at
 * https://api-docs.deepseek.com/api/create-message/. The app uses it only for the `web_search`
 * server tool, the documented search of `deepseek-v4-pro`. It has no JSON mode, so the prompt
 * alone asks for the JSON. Thinking is left on, as the service's default.
 */
internal object DeepSeekMessages {
    const val PATH = "anthropic/v1/messages"

    fun body(request: LLMRequest): JsonObject = buildJsonObject {
        put("model", request.model)
        put("system", request.instructions)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "user")
                put("content", request.content)
            }
        }
        put("max_tokens", request.maxOutputTokens)
        request.temperature?.let { put("temperature", it) }
        // The service's own limit of searches, 5 as documented, is kept.
        putJsonArray("tools") {
            addJsonObject {
                put("type", "web_search_20250305")
                put("name", "web_search")
            }
        }
    }

    fun read(answer: JsonObject, request: LLMRequest, key: ApiKey): LLMResult<LLMResponse> {
        when (val reason = answer.child("stop_reason").string()) {
            "max_tokens" -> return LLMResult.Failure(LLMError.Truncated)
            "refusal" -> return LLMResult.Failure(LLMError.Blocked(reason))
        }
        val blocks = answer.child("content").items()
        val textBlocks = blocks.filter { it.child("type").string() == "text" }
        // A citation starts a new text block, so the blocks are parts of one text.
        val text = textBlocks.joinToString("") { it.child("text").string().orEmpty() }
        if (text.isBlank()) {
            // A generation may fail after HTTP 200: `{"type": "error", "error", "usage"}`.
            val message = safeDetail(answer.child("error").child("message").string(), key)
            return LLMResult.Failure(LLMError.InvalidResponse(message.ifEmpty { "The answer has no text" }))
        }
        // A failed search has an error item instead of results.
        val found = blocks.filter { it.child("type").string() == "web_search_tool_result" }
            .flatMap { it.child("content").items() }
            .filter { it.child("type").string() == "web_search_result" }
            .mapNotNull { deepSeekSource(it, dateField = "page_age") }
        val known = found.associateBy { it.url }
        val cited = textBlocks.flatMap { it.child("citations").items() }
            .filter { it.child("type").string() == "web_search_result_location" }
            // `cited_text` repeats the answer, so it does not describe the source.
            .mapNotNull { deepSeekCitation(it, known) }
        return LLMResult.Success(
            LLMResponse(
                text = text,
                model = answer.child("model").string() ?: request.model,
                citations = deepSeekSources(cited, found),
                searchPerformed = found.isNotEmpty() || cited.isNotEmpty(),
                usage = usage(answer.child("usage")),
            ),
        )
    }

    /** Here `input_tokens` are only those not served from the cache. */
    private fun usage(usage: JsonElement?): TokenUsage? {
        val uncached = usage.child("input_tokens").int() ?: return null
        val output = usage.child("output_tokens").int() ?: return null
        val cached = usage.child("cache_read_input_tokens").int() ?: 0
        val written = usage.child("cache_creation_input_tokens").int() ?: 0
        return TokenUsage(uncached + cached + written, output, cachedInputTokens = cached)
    }
}
