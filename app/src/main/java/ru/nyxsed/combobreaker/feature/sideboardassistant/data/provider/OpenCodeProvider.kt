package ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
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
import java.util.UUID

/**
 * The OpenCode Go API (`https://opencode.ai/inference/go`): the model list at `v1/models` and
 * OpenAI Chat Completions at `openai/v1/chat/completions`, as described at
 * https://opencode.ai/docs/console/go/ and https://opencode.ai/docs/console/api/inference/.
 * Every text model also answers through Chat Completions: Console translates the request.
 * The service has no web search. Go asks clients for their own user agent (the shared client
 * sends it) and for a stable session id.
 */
class OpenCodeProvider(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = BASE_URL.toHttpUrl(),
) : LLMProvider {

    override val type = AIProviderType.OPENCODE

    private val json = Json { ignoreUnknownKeys = true }

    /** One app is one conversation for Console: the id keeps the routing and the cache stable. */
    private val session = "ses_" + UUID.randomUUID().toString().replace("-", "")

    /** The list needs the key, so it fails for a wrong one. Without a Go subscription it is 403. */
    override suspend fun checkConnection(key: ApiKey): LLMResult<Unit> =
        when (val result = send(request("v1/models", key).get().build(), key)) {
            is LLMResult.Success -> LLMResult.Success(Unit)
            is LLMResult.Failure -> result
        }

    override suspend fun listModels(key: ApiKey): LLMResult<List<LLMModel>> {
        val answer = when (val result = send(request("v1/models", key).get().build(), key)) {
            is LLMResult.Success -> result.value
            is LLMResult.Failure -> return result
        }
        val models = answer.child("data").items().mapNotNull { model ->
            val id = model.child("id").string() ?: return@mapNotNull null
            // Image, video and embedding models are listed too; only chat models are offered.
            val kind = model.child("type").string()
            if (kind != null && kind != "chat") return@mapNotNull null
            // A model says whether it follows a JSON Schema; the JSON mode has no field of its own.
            val schema = (model.child("capabilities").child("structured_output") as? JsonPrimitive)?.booleanOrNull
            fun support(value: Boolean?): Support = when (value) {
                true -> Support.YES
                false -> Support.NO
                null -> Support.UNKNOWN
            }
            LLMModel(
                id = id,
                name = model.child("name").string() ?: id,
                structuredOutput = support(schema),
                jsonMode = support(schema),
                // No web search is described for this API.
                webSearch = Support.NO,
                contextLength = model.child("limit").child("context").int(),
                maxOutputTokens = model.child("limit").child("output").int(),
                inputPricePerMillion = pricePerMillion(model, "input"),
                outputPricePerMillion = pricePerMillion(model, "output"),
            )
        }
        return LLMResult.Success(models.sortedBy { it.id })
    }

    /** USD per million tokens, as the model list states them; `0` is a free model. */
    private fun pricePerMillion(model: JsonElement, direction: String): Double? =
        model.child("cost").child("text").child(direction).child("price").string()?.toDoubleOrNull()

    override fun unlistedModel(id: String) = LLMModel(id.trim(), webSearch = Support.NO)

    override suspend fun generate(request: LLMRequest, key: ApiKey): LLMResult<LLMResponse> {
        val body = body(request).toString().toRequestBody(JSON)
        val answer = when (val result = send(request(CHAT_PATH, key).post(body).build(), key)) {
            is LLMResult.Success -> result.value
            is LLMResult.Failure -> return result
        }
        return read(answer, request)
    }

    /**
     * The docs do not describe the requested answer format, so the OpenAI shape is used and the
     * app checks the answer itself. The schema is not marked strict: the service may translate
     * the request for a model of another API.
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
        put("max_completion_tokens", request.maxOutputTokens)
        request.temperature?.let { put("temperature", it) }
        when (request.outputMode) {
            OutputMode.JSON_SCHEMA -> putJsonObject("response_format") {
                put("type", "json_schema")
                putJsonObject("json_schema") {
                    put("name", SCHEMA_NAME)
                    put("schema", request.schema)
                }
            }
            OutputMode.JSON -> putJsonObject("response_format") { put("type", "json_object") }
            OutputMode.TEXT -> Unit
        }
    }

    private fun read(answer: JsonObject, request: LLMRequest): LLMResult<LLMResponse> {
        val choice = answer.child("choices").items().firstOrNull()
            ?: return LLMResult.Failure(LLMError.InvalidResponse("The answer has no choices"))
        when (val reason = choice.child("finish_reason").string()) {
            "length" -> return LLMResult.Failure(LLMError.Truncated)
            "content_filter" -> return LLMResult.Failure(LLMError.Blocked(reason))
            "insufficient_system_resource" -> return LLMResult.Failure(LLMError.Server(503))
        }
        val message = choice.child("message")
        message.child("refusal").string()?.takeIf { it.isNotBlank() }?.let {
            return LLMResult.Failure(LLMError.Blocked(it.take(MAX_SNIPPET)))
        }
        val text = message.child("content").string()
        if (text.isNullOrBlank()) return LLMResult.Failure(LLMError.InvalidResponse("The answer has no text"))
        return LLMResult.Success(
            LLMResponse(
                text = text,
                model = answer.child("model").string() ?: request.model,
                usage = usage(answer.child("usage")),
            ),
        )
    }

    /** `completion_tokens` include the reasoning; [TokenUsage] wants the cached input apart. */
    private fun usage(usage: JsonElement?): TokenUsage? {
        val input = usage.child("prompt_tokens").int() ?: return null
        val output = usage.child("completion_tokens").int() ?: return null
        val cached = usage.child("opencode").child("tokens").child("cache_read").int() ?: 0
        return TokenUsage(input, output, cachedInputTokens = cached)
    }

    private fun request(path: String, key: ApiKey): Request.Builder = Request.Builder()
        .url(baseUrl.newBuilder().addPathSegments(path).build())
        .header("Authorization", "Bearer ${key.value}")
        .header(SESSION_HEADER, session)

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
        // Errors are `{"error": {"type", "message"}}`; a missing Go subscription is HTTP 403.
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
        const val BASE_URL = "https://opencode.ai/inference/go/"
        private const val CHAT_PATH = "openai/v1/chat/completions"
        private const val SCHEMA_NAME = "sideboard_assistant_answer"
        private const val MAX_SNIPPET = 160
        private const val SESSION_HEADER = "x-opencode-session"
        private val JSON = "application/json".toMediaType()
    }
}
