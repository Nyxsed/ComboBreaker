package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.OutputPreference
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support
import javax.inject.Inject

/** The AI services the app can talk to. */
class LLMProviders(providers: List<LLMProvider>) {
    private val byType = providers.associateBy { it.type }

    val types: List<AIProviderType> = providers.map { it.type }

    operator fun get(type: AIProviderType?): LLMProvider? = byType[type]
}

/** Where an API request would go now. The user sees this before anything is sent. */
data class ApiTarget(
    val provider: AIProviderType? = null,
    val model: LLMModel? = null,
    /** Why nothing can be sent; `null` when a request is possible. */
    val problem: LLMError? = LLMError.NoProvider,
    /** Web research may be asked for: allowed in the settings and not ruled out by the model. */
    val canSearchWeb: Boolean = false,
    /** The service does not say whether the model can search. */
    val isWebSupportUnknown: Boolean = false,
    val outputMode: OutputMode = OutputMode.JSON_SCHEMA,
) {
    val isReady: Boolean get() = problem == null
}

object ApiTargetRules {

    fun target(settings: AIProviderSettings, storedKeys: Set<AIProviderType>): ApiTarget {
        val provider = settings.provider
        val model = settings.model
        val problem = when {
            provider == null -> LLMError.NoProvider
            !settings.isApiAllowed -> LLMError.ApiDisabled
            provider !in storedKeys -> LLMError.MissingKey
            model == null -> LLMError.NoModel
            else -> null
        }
        return ApiTarget(
            provider = provider,
            model = model,
            problem = problem,
            canSearchWeb = settings.isWebSearchAllowed && model != null && model.webSearch != Support.NO,
            isWebSupportUnknown = model?.webSearch == Support.UNKNOWN,
            outputMode = outputMode(settings.outputPreference, model),
        )
    }

    /** The strictest format that the preference allows and the model does not rule out. */
    fun outputMode(preference: OutputPreference, model: LLMModel?): OutputMode {
        val schema = model?.structuredOutput != Support.NO
        val json = model?.jsonMode != Support.NO
        return when {
            preference == OutputPreference.AUTO && schema -> OutputMode.JSON_SCHEMA
            preference != OutputPreference.PROMPT_ONLY && json -> OutputMode.JSON
            else -> OutputMode.TEXT
        }
    }
}

class ObserveApiTargetUseCase @Inject constructor(
    private val settings: AiSettingsRepository,
    private val keys: ApiKeyStore,
) {
    operator fun invoke(): Flow<ApiTarget> =
        combine(settings.settings, keys.storedKeys, ApiTargetRules::target)
}

/** An answer with the service that gave it. */
data class ApiAnswer(val provider: AIProviderType, val response: LLMResponse)

/**
 * Sends one request as the settings say. It is sent exactly once: a failed request is only
 * repeated when the user asks, and no other model or service is tried instead.
 */
class GenerateAiAnswerUseCase @Inject constructor(
    private val settings: AiSettingsRepository,
    private val keys: ApiKeyStore,
    private val providers: LLMProviders,
) {
    suspend operator fun invoke(
        instructions: String,
        content: String,
        schema: JsonObject,
        webResearch: Boolean,
    ): LLMResult<ApiAnswer> {
        val current = settings.settings.first()
        val target = ApiTargetRules.target(current, keys.storedKeys.first())
        target.problem?.let { return LLMResult.Failure(it) }
        val type = checkNotNull(target.provider)
        val provider = providers[type] ?: return LLMResult.Failure(LLMError.NoProvider)
        val model = checkNotNull(target.model)
        // Stored but unreadable, e.g. after the Keystore lost its key.
        val key = keys.get(type) ?: return LLMResult.Failure(LLMError.MissingKey)
        val request = LLMRequest(
            model = model.id,
            instructions = instructions,
            content = content,
            schema = schema,
            outputMode = target.outputMode,
            webSearch = webResearch && target.canSearchWeb,
            maxOutputTokens = model.maxOutputTokens
                ?.let { minOf(it, current.maxOutputTokens) }
                ?: current.maxOutputTokens,
            temperature = current.temperature,
        )
        return when (val result = provider.generate(request, key)) {
            is LLMResult.Success -> LLMResult.Success(ApiAnswer(type, result.value))
            is LLMResult.Failure -> result
        }
    }
}

/** The calls of the settings screen, which use a stored key and generate nothing. */
class AiProviderAccessUseCase @Inject constructor(
    private val keys: ApiKeyStore,
    private val providers: LLMProviders,
) {
    val types: List<AIProviderType> get() = providers.types

    suspend fun checkConnection(type: AIProviderType): LLMResult<Unit> =
        withKey(type) { provider, key -> provider.checkConnection(key) }

    suspend fun listModels(type: AIProviderType): LLMResult<List<LLMModel>> =
        withKey(type) { provider, key -> provider.listModels(key) }

    fun unlistedModel(type: AIProviderType, id: String): LLMModel? =
        providers[type]?.unlistedModel(id)?.takeIf { it.id.isNotEmpty() }

    private suspend fun <T> withKey(
        type: AIProviderType,
        call: suspend (LLMProvider, ApiKey) -> LLMResult<T>,
    ): LLMResult<T> {
        val provider = providers[type] ?: return LLMResult.Failure(LLMError.NoProvider)
        val key = keys.get(type) ?: return LLMResult.Failure(LLMError.MissingKey)
        return call(provider, key)
    }
}
