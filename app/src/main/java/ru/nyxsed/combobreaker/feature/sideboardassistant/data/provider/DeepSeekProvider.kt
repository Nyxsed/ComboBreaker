package ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeepSeekWebSearch
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.TokenUsage
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support

/**
 * The DeepSeek API (`https://api.deepseek.com`): `models` and `chat/completions`, as described at
 * https://api-docs.deepseek.com/. It has a JSON mode but no JSON Schema. The web search of Flash
 * is the `deepseek_web_search` tool (https://api-docs.deepseek.com/guides/web_tools/), which the
 * service runs itself; it does not go together with the JSON mode. Pro searches through another
 * format, [DeepSeekMessages].
 */
class DeepSeekProvider(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = BASE_URL.toHttpUrl(),
) : LLMProvider {

    override val type = AIProviderType.DEEPSEEK

    private val json = Json { ignoreUnknownKeys = true }

    /** The model list needs the key, so it fails for a wrong one. */
    override suspend fun checkConnection(key: ApiKey): LLMResult<Unit> =
        when (val result = send(request("models", key).get().build(), key)) {
            is LLMResult.Success -> LLMResult.Success(Unit)
            is LLMResult.Failure -> result
        }

    override suspend fun listModels(key: ApiKey): LLMResult<List<LLMModel>> {
        val answer = when (val result = send(request("models", key).get().build(), key)) {
            is LLMResult.Success -> result.value
            is LLMResult.Failure -> return result
        }
        val models = answer.child("data").items().mapNotNull { model ->
            val id = model.child("id").string() ?: return@mapNotNull null
            unlistedModel(id).copy(
                name = model.child("name").string() ?: id,
                contextLength = model.child("context_window").int(),
                maxOutputTokens = model.child("max_output_tokens").int(),
            )
        }
        return LLMResult.Success(models.sortedBy { it.id })
    }

    override fun unlistedModel(id: String) = LLMModel(
        id = id.trim(),
        structuredOutput = Support.NO,
        jsonMode = Support.YES,
        webSearch = DeepSeekWebSearch.support(id.trim()),
    )

    override suspend fun generate(request: LLMRequest, key: ApiKey): LLMResult<LLMResponse> {
        // Pro searches only through the Messages API; everything else goes to chat/completions.
        val isMessages = request.webSearch && DeepSeekWebSearch.usesMessagesApi(request.model)
        val path = if (isMessages) DeepSeekMessages.PATH else "chat/completions"
        val sent = if (isMessages) DeepSeekMessages.body(request) else body(request)
        val body = sent.toString().toRequestBody(JSON)
        val answer = when (val result = send(request(path, key).post(body).build(), key)) {
            is LLMResult.Success -> result.value
            is LLMResult.Failure -> return result
        }
        return if (isMessages) DeepSeekMessages.read(answer, request, key) else read(answer, request, key)
    }

    /**
     * Thinking is on unless asked otherwise; the app keeps the service's default. With it the web
     * search is the "deep thinking search": several searches and pages opened in one request.
     */
    internal fun body(request: LLMRequest): JsonObject = buildJsonObject {
        put("model", request.model)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "system")
                put("content", request.instructions)
            }
            addJsonObject {
                put("role", "user")
                put("content", request.content)
            }
        }
        put("max_tokens", request.maxOutputTokens)
        request.temperature?.let { put("temperature", it) }
        if (request.webSearch) {
            putJsonArray("tools") { addJsonObject { put("type", WEB_SEARCH_TOOL) } }
        }
        // There is no JSON Schema mode; the prompt carries the schema and the word "JSON". With the
        // web tools any format but text is HTTP 400, so the prompt alone asks for the JSON then.
        if (request.outputMode != OutputMode.TEXT && !request.webSearch) {
            putJsonObject("response_format") { put("type", "json_object") }
        }
    }

    private fun read(answer: JsonObject, request: LLMRequest, key: ApiKey): LLMResult<LLMResponse> {
        val choice = answer.child("choices").items().firstOrNull()
            ?: return LLMResult.Failure(
                // With the web tools a generation may fail after HTTP 200: `{"error", "usage"}`.
                LLMError.InvalidResponse(
                    safeDetail(answer.child("error").child("message").string(), key)
                        .ifEmpty { "The answer has no choices" },
                ),
            )
        when (val reason = choice.child("finish_reason").string()) {
            "length" -> return LLMResult.Failure(LLMError.Truncated)
            "content_filter" -> return LLMResult.Failure(LLMError.Blocked(reason))
            "insufficient_system_resource" -> return LLMResult.Failure(LLMError.Server(503))
            "aborted" -> return LLMResult.Failure(LLMError.InvalidResponse("The answer was aborted"))
        }
        val message = choice.child("message")
        message.child("refusal").string()?.takeIf { it.isNotBlank() }?.let {
            return LLMResult.Failure(LLMError.Blocked(it.take(MAX_REFUSAL)))
        }
        // The JSON mode may answer with nothing but spaces.
        val text = message.child("content").string()
        if (text.isNullOrBlank()) return LLMResult.Failure(LLMError.InvalidResponse("The answer has no text"))
        val search = if (request.webSearch) webSearch(message) else NO_SEARCH
        return LLMResult.Success(
            LLMResponse(
                text = text,
                model = answer.child("model").string() ?: request.model,
                citations = search.sources,
                searchPerformed = search.isPerformed,
                usage = usage(answer.child("usage")),
            ),
        )
    }

    private data class Search(val isPerformed: Boolean, val sources: List<ResearchSource>)

    /**
     * What the extension fields of the [message] say about the search. `message.annotations` are
     * the pages the answer cites; `message.server_tool_calls` hold every step with the pages it
     * found or opened. A JSON answer may cite nothing, so without citations the opened pages and
     * then the search results are the sources.
     */
    private fun webSearch(message: JsonElement?): Search {
        val done = message.child("server_tool_calls").items()
            .flatMap { it.child("calls").items() }
            .filter { it.child("type").string() == WEB_SEARCH_TOOL && it.child("status").string() == "completed" }
        val opened = done.mapNotNull { deepSeekSource(it.child("page"), dateField = "published_at") }
        val found = done.flatMap { it.child("sources").items() }
            .mapNotNull { deepSeekSource(it, dateField = "published_at") }
        val known = (found + opened).associateBy { it.url }
        val cited = message.child("annotations").items()
            .filter { it.child("type").string() == "url_citation" }
            .mapNotNull { deepSeekCitation(it.child("url_citation"), known) }
        return Search(
            isPerformed = done.isNotEmpty() || cited.isNotEmpty(),
            sources = deepSeekSources(cited, opened + found),
        )
    }

    /** `completion_tokens` include the reasoning, which is billed as output. */
    private fun usage(usage: JsonElement?): TokenUsage? {
        val input = usage.child("prompt_tokens").int() ?: return null
        val output = usage.child("completion_tokens").int() ?: return null
        return TokenUsage(input, output, cachedInputTokens = usage.child("prompt_cache_hit_tokens").int() ?: 0)
    }

    private fun request(path: String, key: ApiKey): Request.Builder = Request.Builder()
        .url(baseUrl.newBuilder().addPathSegments(path).build())
        .header("Authorization", "Bearer ${key.value}")

    private suspend fun send(request: Request, key: ApiKey): LLMResult<JsonObject> {
        val answer = when (val outcome = client.answer(request)) {
            is HttpOutcome.Failed -> return LLMResult.Failure(outcome.error)
            is HttpOutcome.Answered -> outcome.answer
        }
        val parsed = json.parseObject(answer.body)
        if (answer.code in 200..299) {
            return parsed?.let { LLMResult.Success(it) }
                ?: LLMResult.Failure(LLMError.InvalidResponse("Not a JSON answer"))
        }
        // The docs do not describe the error body; the OpenAI shape is read if it is there.
        val detail = safeDetail(parsed.child("error").child("message").string(), key)
        return LLMResult.Failure(error(answer, detail))
    }

    private fun error(answer: HttpAnswer, detail: String): LLMError = when {
        answer.code == 400 && isAboutContextLength(detail) -> LLMError.ContextTooLong(detail)
        answer.code == 400 && isAboutStructuredOutput(detail) -> LLMError.UnsupportedStructuredOutput(detail)
        answer.code == 400 || answer.code == 422 -> LLMError.InvalidRequest(detail)
        answer.code == 401 -> LLMError.Unauthorized(detail)
        answer.code == 402 -> LLMError.PaymentRequired(detail)
        answer.code == 403 -> LLMError.Forbidden(detail)
        answer.code == 404 -> LLMError.ModelUnavailable(detail)
        answer.code == 408 -> LLMError.Timeout
        answer.code == 413 -> LLMError.ContextTooLong(detail)
        answer.code == 429 -> LLMError.RateLimited(answer.retryAfterSeconds, detail)
        answer.code >= 500 -> LLMError.Server(answer.code)
        else -> LLMError.InvalidRequest(detail.ifEmpty { "HTTP ${answer.code}" })
    }

    companion object {
        const val BASE_URL = "https://api.deepseek.com/"
        private const val MAX_REFUSAL = 160
        private const val WEB_SEARCH_TOOL = "deepseek_web_search"
        private val NO_SEARCH = Search(isPerformed = false, sources = emptyList())
        private val JSON = "application/json".toMediaType()
    }
}
