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
import java.util.Base64

/**
 * The Gemini API of Google, `v1beta`: `models` and `models/{model}:generateContent`. Names of
 * fields follow the API's discovery document
 * (https://generativelanguage.googleapis.com/$discovery/rest?version=v1beta); the structured
 * answer (`generationConfig.responseFormat.text`) and the error of a wrong key were also checked
 * against the real service. The model list does not say what a model supports.
 */
class GeminiProvider(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = BASE_URL.toHttpUrl(),
) : LLMProvider {

    override val type = AIProviderType.GEMINI

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun checkConnection(key: ApiKey): LLMResult<Unit> {
        val url = baseUrl.newBuilder().addPathSegments("v1beta/models").addQueryParameter("pageSize", "1").build()
        return when (val result = send(request(url, key).get().build(), key)) {
            is LLMResult.Success -> LLMResult.Success(Unit)
            is LLMResult.Failure -> result
        }
    }

    override suspend fun listModels(key: ApiKey): LLMResult<List<LLMModel>> {
        val models = mutableListOf<LLMModel>()
        var pageToken: String? = null
        var pages = 0
        do {
            val url = baseUrl.newBuilder().addPathSegments("v1beta/models")
                .addQueryParameter("pageSize", "1000")
                .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                .build()
            val page = when (val result = send(request(url, key).get().build(), key)) {
                is LLMResult.Success -> result.value
                is LLMResult.Failure -> return result
            }
            page.child("models").items()
                .filter { model -> model.child("supportedGenerationMethods").items().any { it.string() == "generateContent" } }
                .mapNotNullTo(models) { model ->
                    val name = model.child("name").string() ?: return@mapNotNullTo null
                    LLMModel(
                        id = name.removePrefix("models/"),
                        name = model.child("displayName").string() ?: name,
                        contextLength = (model.child("inputTokenLimit") as? JsonPrimitive)?.intOrNull,
                        maxOutputTokens = (model.child("outputTokenLimit") as? JsonPrimitive)?.intOrNull,
                    )
                }
            pageToken = page.child("nextPageToken").string()
        } while (pageToken != null && ++pages < MAX_PAGES)
        return LLMResult.Success(models.sortedBy { it.id })
    }

    override fun unlistedModel(id: String) = LLMModel(id.trim().removePrefix("models/"))

    override suspend fun generate(request: LLMRequest, key: ApiKey): LLMResult<LLMResponse> {
        // The model id becomes a path segment, so it cannot change the address.
        val url = baseUrl.newBuilder()
            .addPathSegments("v1beta/models")
            .addPathSegment("${request.model.removePrefix("models/")}:generateContent")
            .build()
        val body = body(request).toString().toRequestBody(JSON)
        val answer = when (val result = send(request(url, key).post(body).build(), key)) {
            is LLMResult.Success -> result.value
            is LLMResult.Failure -> return result
        }
        return read(answer, request)
    }

    internal fun body(request: LLMRequest): JsonObject = buildJsonObject {
        putJsonObject("systemInstruction") {
            putJsonArray("parts") { addJsonObject { put("text", request.instructions) } }
        }
        putJsonArray("contents") {
            addJsonObject {
                put("role", "user")
                putJsonArray("parts") {
                    addJsonObject { put("text", request.content) }
                    request.image?.let { image ->
                        addJsonObject {
                            putJsonObject("inlineData") {
                                put("mimeType", "image/jpeg")
                                put("data", Base64.getEncoder().encodeToString(image.jpeg))
                            }
                        }
                    }
                }
            }
        }
        putJsonObject("generationConfig") {
            put("maxOutputTokens", request.maxOutputTokens)
            request.temperature?.let { put("temperature", it) }
            when (request.outputMode) {
                OutputMode.JSON_SCHEMA -> putJsonObject("responseFormat") {
                    putJsonObject("text") {
                        put("mimeType", "APPLICATION_JSON")
                        put("schema", supportedSchema(request.schema))
                    }
                }
                OutputMode.JSON -> put("responseMimeType", "application/json")
                OutputMode.TEXT -> Unit
            }
        }
        if (request.webSearch) {
            putJsonArray("tools") { addJsonObject { putJsonObject("googleSearch") {} } }
        }
    }

    private fun read(answer: JsonObject, request: LLMRequest): LLMResult<LLMResponse> {
        answer.child("promptFeedback").child("blockReason").string()?.let {
            return LLMResult.Failure(LLMError.Blocked(it))
        }
        val candidate = answer.child("candidates").items().firstOrNull()
            ?: return LLMResult.Failure(LLMError.InvalidResponse("The answer has no candidates"))
        val reason = candidate.child("finishReason").string()
        if (reason == "MAX_TOKENS") return LLMResult.Failure(LLMError.Truncated)
        val text = candidate.child("content").child("parts").items()
            // Parts marked as thoughts are not the answer.
            .filter { it.child("thought").string() != "true" }
            .mapNotNull { it.child("text").string() }
            .joinToString("")
        if (reason != null && reason != "STOP") return LLMResult.Failure(LLMError.Blocked(reason))
        if (text.isBlank()) return LLMResult.Failure(LLMError.InvalidResponse("The answer has no text"))

        val grounding = candidate.child("groundingMetadata")
        val citations = grounding.child("groundingChunks").items().mapNotNull { chunk ->
            val web = chunk.child("web")
            val uri = web.child("uri").string() ?: return@mapNotNull null
            ResearchSource(title = web.child("title").string() ?: uri, url = uri)
        }
        val searched = citations.isNotEmpty() || grounding.child("webSearchQueries").items().isNotEmpty()
        return LLMResult.Success(
            LLMResponse(
                text = text,
                model = answer.child("modelVersion").string() ?: request.model,
                citations = citations,
                searchPerformed = request.webSearch && searched,
            ),
        )
    }

    private fun request(url: HttpUrl, key: ApiKey): Request.Builder =
        // The key goes in a header, never in the address.
        Request.Builder().url(url).header("x-goog-api-key", key.value)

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
        return LLMResult.Failure(error(answer, parsed, key))
    }

    /** Errors are `{"error": {"code", "message", "status", "details": [...]}}`. */
    private fun error(answer: HttpAnswer, body: JsonObject?, key: ApiKey): LLMError {
        val error = body.child("error")
        val detail = safeDetail(error.child("message").string(), key)
        val details = error.child("details").items()
        // A wrong key is answered with 400, not 401.
        val isBadKey = details.any { it.child("reason").string() == "API_KEY_INVALID" }
        return when {
            isBadKey || answer.code == 401 -> LLMError.Unauthorized(detail)
            answer.code == 400 && isAboutContextLength(detail) -> LLMError.ContextTooLong(detail)
            answer.code == 400 && isAboutStructuredOutput(detail) -> LLMError.UnsupportedStructuredOutput(detail)
            answer.code == 400 -> LLMError.InvalidRequest(detail)
            answer.code == 403 -> LLMError.Forbidden(detail)
            answer.code == 404 -> LLMError.ModelUnavailable(detail)
            answer.code == 429 -> LLMError.RateLimited(answer.retryAfterSeconds ?: retryDelay(details), detail)
            answer.code == 504 -> LLMError.Timeout
            answer.code >= 500 -> LLMError.Server(answer.code)
            else -> LLMError.InvalidRequest(detail.ifEmpty { "HTTP ${answer.code}" })
        }
    }

    /** `google.rpc.RetryInfo.retryDelay`, a duration such as `37s`. */
    private fun retryDelay(details: List<JsonElement>): Long? =
        details.firstNotNullOfOrNull { it.child("retryDelay").string() }
            ?.removeSuffix("s")?.toDoubleOrNull()?.toLong()

    /** Keywords of JSON Schema the API documents as supported; the others are left out. */
    internal fun supportedSchema(schema: JsonElement): JsonElement = when (schema) {
        is JsonObject -> JsonObject(
            schema.filterKeys { it in SCHEMA_KEYWORDS }.mapValues { (name, value) ->
                // The names under "properties" are field names, not keywords.
                if (name == "properties" && value is JsonObject) {
                    JsonObject(value.mapValues { supportedSchema(it.value) })
                } else {
                    supportedSchema(value)
                }
            },
        )
        is JsonArray -> JsonArray(schema.map(::supportedSchema))
        else -> schema
    }

    companion object {
        const val BASE_URL = "https://generativelanguage.googleapis.com/"
        private const val MAX_PAGES = 10
        private val JSON = "application/json".toMediaType()

        private val SCHEMA_KEYWORDS = setOf(
            "type", "format", "title", "description", "enum", "items", "prefixItems", "minItems", "maxItems",
            "minimum", "maximum", "anyOf", "oneOf", "properties", "additionalProperties", "required",
        )
    }
}
