package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.TokenUsage

/*
 * What the app needs from a language model service, whatever the service is.
 */

/** A secret. It prints as stars, so it cannot get into a log or an error by accident. */
class ApiKey(val value: String) {
    override fun toString(): String = "ApiKey(***)"
    override fun equals(other: Any?): Boolean = other is ApiKey && other.value == value
    override fun hashCode(): Int = value.hashCode()
}

/** Whether a model can do something; [UNKNOWN] when the service does not tell. */
enum class Support { YES, NO, UNKNOWN }

@Serializable
data class LLMModel(
    val id: String,
    val name: String = id,
    /** Answers that are guaranteed to follow a JSON Schema. */
    val structuredOutput: Support = Support.UNKNOWN,
    /** Answers that are guaranteed to be JSON. */
    val jsonMode: Support = Support.UNKNOWN,
    val webSearch: Support = Support.UNKNOWN,
    val contextLength: Int? = null,
    val maxOutputTokens: Int? = null,
    /** Current list prices in USD per million tokens, if the service publishes them. */
    val inputPricePerMillion: Double? = null,
    val outputPricePerMillion: Double? = null,
)

enum class OutputMode { JSON_SCHEMA, JSON, TEXT }

/** A picture sent with a request. Only the Gemini provider sends it. */
class LLMImage(val jpeg: ByteArray)

data class LLMRequest(
    val model: String,
    val instructions: String,
    val content: String,
    /** JSON Schema of the answer; sent only with [OutputMode.JSON_SCHEMA]. */
    val schema: JsonObject,
    val outputMode: OutputMode,
    val webSearch: Boolean,
    val maxOutputTokens: Int,
    /** `null` leaves the model's own default. */
    val temperature: Double? = null,
    val image: LLMImage? = null,
)

data class LLMResponse(
    val text: String,
    /** The model that answered, as the service names it. */
    val model: String,
    /** Pages the service reports its web search used. */
    val citations: List<ResearchSource> = emptyList(),
    val searchPerformed: Boolean = false,
    /** `null` when the provider's token counts are not read. */
    val usage: TokenUsage? = null,
)

/** Everything that can go wrong with a request. [detail] is a short message of the service. */
sealed interface LLMError {
    data object ApiDisabled : LLMError
    data object NoProvider : LLMError
    data object MissingKey : LLMError
    data object NoModel : LLMError

    /** HTTP 400. */
    data class InvalidRequest(val detail: String) : LLMError

    /** The key is not accepted. */
    data class Unauthorized(val detail: String) : LLMError

    /** HTTP 402: no credits left. */
    data class PaymentRequired(val detail: String) : LLMError

    data class Forbidden(val detail: String) : LLMError

    /** HTTP 429: too many requests or the quota is used up. */
    data class RateLimited(val retryAfterSeconds: Long?, val detail: String) : LLMError

    data class ModelUnavailable(val detail: String) : LLMError
    data class ContextTooLong(val detail: String) : LLMError
    data class UnsupportedStructuredOutput(val detail: String) : LLMError
    data class Server(val httpCode: Int) : LLMError
    data object Timeout : LLMError
    data object NoNetwork : LLMError

    /** The service refused to answer, e.g. its content filter. */
    data class Blocked(val reason: String) : LLMError

    /** The answer was cut off at the size limit. */
    data object Truncated : LLMError

    data class InvalidResponse(val detail: String) : LLMError
}

sealed interface LLMResult<out T> {
    data class Success<T>(val value: T) : LLMResult<T>
    data class Failure(val error: LLMError) : LLMResult<Nothing>
}

/**
 * One language model service. Calls never throw (except cancellation) and are never repeated
 * automatically: a request may cost money.
 */
interface LLMProvider {
    val type: AIProviderType

    /** Checks that the key is accepted, without generating anything. */
    suspend fun checkConnection(key: ApiKey): LLMResult<Unit>

    /** The models available for generating text. */
    suspend fun listModels(key: ApiKey): LLMResult<List<LLMModel>>

    /** What is known about a model that is not in a list, e.g. typed by hand. */
    fun unlistedModel(id: String): LLMModel

    suspend fun generate(request: LLMRequest, key: ApiKey): LLMResult<LLMResponse>
}

/** The user's API keys, encrypted on the device. */
interface ApiKeyStore {
    /** The providers a key is stored for. */
    val storedKeys: Flow<Set<AIProviderType>>

    suspend fun get(provider: AIProviderType): ApiKey?

    /** @return `false` if the key could not be stored. */
    suspend fun save(provider: AIProviderType, key: ApiKey): Boolean

    suspend fun delete(provider: AIProviderType)
}

interface AiSettingsRepository {
    val settings: Flow<AIProviderSettings>

    suspend fun update(change: (AIProviderSettings) -> AIProviderSettings)
}
