package ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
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
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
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
 * The OpenRouter API (`https://openrouter.ai/api/v1`): `models`, `key` and `chat/completions`,
 * as described by its OpenAPI document (https://openrouter.ai/openapi.json) and its guides on
 * structured outputs and the web search plugin. What a model supports comes from the
 * `supported_parameters` of the model list; no model is built into the app.
 */
class OpenRouterProvider(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = BASE_URL.toHttpUrl(),
) : LLMProvider {

    override val type = AIProviderType.OPENROUTER

    private val json = Json { ignoreUnknownKeys = true }

    /** `GET /key` describes the key, so it fails for a wrong one. */
    override suspend fun checkConnection(key: ApiKey): LLMResult<Unit> =
        when (val result = send(request("key", key).get().build(), key)) {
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
            val parameters = model.child("supported_parameters").items().mapNotNull { it.string() }.toSet()
            fun support(name: String) = if (name in parameters) Support.YES else Support.NO
            LLMModel(
                id = id,
                name = model.child("name").string() ?: id,
                structuredOutput = support("structured_outputs"),
                jsonMode = support("response_format"),
                // The web plugin works with any model.
                webSearch = Support.YES,
                contextLength = (model.child("context_length") as? JsonPrimitive)?.intOrNull,
                inputPricePerMillion = pricePerMillion(model.child("pricing").child("prompt")),
                outputPricePerMillion = pricePerMillion(model.child("pricing").child("completion")),
            )
        }
        return LLMResult.Success(models.sortedBy { it.id })
    }

    /** Prices are strings of USD per token; routers state -1 for "it depends". */
    private fun pricePerMillion(value: JsonElement?): Double? =
        value.string()?.toDoubleOrNull()?.takeIf { it >= 0 }?.let { it * 1_000_000 }

    override fun unlistedModel(id: String) = LLMModel(id.trim(), webSearch = Support.YES)

    override suspend fun generate(request: LLMRequest, key: ApiKey): LLMResult<LLMResponse> {
        val body = body(request).toString().toRequestBody(JSON)
        val answer = when (val result = send(request("chat/completions", key).post(body).build(), key)) {
            is LLMResult.Success -> result.value
            is LLMResult.Failure -> return result
        }
        return read(answer, request)
    }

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
            OutputMode.JSON_SCHEMA -> {
                putJsonObject("response_format") {
                    put("type", "json_schema")
                    putJsonObject("json_schema") {
                        put("name", SCHEMA_NAME)
                        put("strict", true)
                        put("schema", strictSchema(request.schema))
                    }
                }
                // Only endpoints that really support the schema may answer.
                putJsonObject("provider") { put("require_parameters", true) }
            }
            OutputMode.JSON -> putJsonObject("response_format") { put("type", "json_object") }
            OutputMode.TEXT -> Unit
        }
        if (request.webSearch) {
            putJsonArray("plugins") { addJsonObject { put("id", "web") } }
        }
    }

    private fun read(answer: JsonObject, request: LLMRequest): LLMResult<LLMResponse> {
        val choice = answer.child("choices").items().firstOrNull()
            ?: return LLMResult.Failure(LLMError.InvalidResponse("The answer has no choices"))
        when (val reason = choice.child("finish_reason").string()) {
            "length" -> return LLMResult.Failure(LLMError.Truncated)
            "content_filter", "error" -> return LLMResult.Failure(LLMError.Blocked(reason))
        }
        val message = choice.child("message")
        message.child("refusal").string()?.takeIf { it.isNotBlank() }?.let {
            return LLMResult.Failure(LLMError.Blocked(it.take(MAX_SNIPPET)))
        }
        val text = message.child("content").string()
        if (text.isNullOrBlank()) return LLMResult.Failure(LLMError.InvalidResponse("The answer has no text"))
        val citations = message.child("annotations").items()
            .filter { it.child("type").string() == "url_citation" }
            .mapNotNull { annotation ->
                val citation = annotation.child("url_citation")
                val url = citation.child("url").string() ?: return@mapNotNull null
                ResearchSource(
                    title = citation.child("title").string()?.takeIf { it.isNotBlank() } ?: url,
                    url = url,
                    // A short beginning of the page text, to tell the sources apart.
                    description = citation.child("content").string()?.trim()?.take(MAX_SNIPPET)?.ifEmpty { null },
                )
            }
        return LLMResult.Success(
            LLMResponse(
                text = text,
                model = answer.child("model").string() ?: request.model,
                citations = citations,
                searchPerformed = request.webSearch && citations.isNotEmpty(),
            ),
        )
    }

    private fun request(path: String, key: ApiKey): Request.Builder = Request.Builder()
        .url(baseUrl.newBuilder().addPathSegments("api/v1/$path").build())
        .header("Authorization", "Bearer ${key.value}")

    private suspend fun send(request: Request, key: ApiKey): LLMResult<JsonObject> {
        val answer = when (val outcome = client.answer(request)) {
            is HttpOutcome.Failed -> return LLMResult.Failure(outcome.error)
            is HttpOutcome.Answered -> outcome.answer
        }
        val parsed = json.parseObject(answer.body)
        // Errors are `{"error": {"code", "message"}}`, sometimes inside a successful response.
        val inBody = parsed.child("error")
        if (answer.code in 200..299 && inBody !is JsonObject) {
            return parsed?.let { LLMResult.Success(it) }
                ?: LLMResult.Failure(LLMError.InvalidResponse("Not a JSON answer"))
        }
        val code = if (answer.code in 200..299) {
            (inBody.child("code") as? JsonPrimitive)?.intOrNull ?: 500
        } else {
            answer.code
        }
        return LLMResult.Failure(error(code, answer, safeDetail(inBody.child("message").string(), key)))
    }

    private fun error(code: Int, answer: HttpAnswer, detail: String): LLMError = when {
        code == 400 && isAboutContextLength(detail) -> LLMError.ContextTooLong(detail)
        code == 400 && isAboutStructuredOutput(detail) -> LLMError.UnsupportedStructuredOutput(detail)
        code == 400 -> LLMError.InvalidRequest(detail)
        code == 401 -> LLMError.Unauthorized(detail)
        code == 402 -> LLMError.PaymentRequired(detail)
        code == 403 -> LLMError.Forbidden(detail)
        // With require_parameters no endpoint may be left that accepts the schema.
        code == 404 && (isAboutStructuredOutput(detail) || "requested parameters" in detail.lowercase()) ->
            LLMError.UnsupportedStructuredOutput(detail)
        code == 404 -> LLMError.ModelUnavailable(detail)
        code == 408 || code == 524 -> LLMError.Timeout
        code == 413 -> LLMError.ContextTooLong(detail)
        code == 429 -> LLMError.RateLimited(answer.retryAfterSeconds, detail)
        code >= 500 -> LLMError.Server(code)
        else -> LLMError.InvalidRequest(detail.ifEmpty { "HTTP $code" })
    }

    /**
     * The strict mode wants every object closed and every property required; an optional one is
     * allowed to be null instead.
     */
    internal fun strictSchema(schema: JsonElement): JsonElement {
        if (schema is JsonArray) return JsonArray(schema.map(::strictSchema))
        if (schema !is JsonObject) return schema
        val properties = schema["properties"] as? JsonObject
        val required = (schema["required"] as? JsonArray)?.mapNotNull { it.string() }.orEmpty()
        val result = schema.filterKeys { it != "minLength" }.mapValues { (name, value) ->
            if (name == "properties") value else strictSchema(value)
        }.toMutableMap()
        if (properties != null) {
            result["properties"] = JsonObject(
                properties.mapValues { (name, value) ->
                    val closed = strictSchema(value) as JsonObject
                    if (name in required) closed else nullable(closed)
                },
            )
            result["required"] = JsonArray(properties.keys.map(::JsonPrimitive))
            result["additionalProperties"] = JsonPrimitive(false)
        }
        return JsonObject(result)
    }

    private fun nullable(schema: JsonObject): JsonObject {
        val type = schema["type"] as? JsonPrimitive ?: return schema
        return JsonObject(schema + ("type" to JsonArray(listOf(type, JsonPrimitive("null")))))
    }

    companion object {
        const val BASE_URL = "https://openrouter.ai/"
        private const val SCHEMA_NAME = "sideboard_assistant_answer"
        private const val MAX_SNIPPET = 160
        private val JSON = "application/json".toMediaType()
    }
}
