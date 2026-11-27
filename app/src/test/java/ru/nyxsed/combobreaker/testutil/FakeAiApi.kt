package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult

class FakeAiSettingsRepository(initial: AIProviderSettings = AIProviderSettings()) : AiSettingsRepository {
    val state = MutableStateFlow(initial)

    override val settings: Flow<AIProviderSettings> = state

    override suspend fun update(change: (AIProviderSettings) -> AIProviderSettings) = state.update(change)
}

class FakeApiKeyStore(initial: Map<AIProviderType, String> = emptyMap()) : ApiKeyStore {
    private val keys = initial.toMutableMap()
    private val stored = MutableStateFlow(keys.keys.toSet())
    var canSave = true

    override val storedKeys: Flow<Set<AIProviderType>> = stored

    override suspend fun get(provider: AIProviderType): ApiKey? = keys[provider]?.let(::ApiKey)

    override suspend fun save(provider: AIProviderType, key: ApiKey): Boolean {
        if (!canSave) return false
        keys[provider] = key.value
        stored.value = keys.keys.toSet()
        return true
    }

    override suspend fun delete(provider: AIProviderType) {
        keys.remove(provider)
        stored.value = keys.keys.toSet()
    }
}

/** A service that answers what the test says, when the test says. */
class FakeLlmProvider(override val type: AIProviderType = AIProviderType.GEMINI) : LLMProvider {
    val requests = mutableListOf<LLMRequest>()
    var models: LLMResult<List<LLMModel>> = LLMResult.Success(emptyList())
    var connection: LLMResult<Unit> = LLMResult.Success(Unit)
    var answer: suspend (LLMRequest) -> LLMResult<LLMResponse> = { error("No request is expected") }

    override suspend fun checkConnection(key: ApiKey) = connection

    override suspend fun listModels(key: ApiKey) = models

    override fun unlistedModel(id: String) = LLMModel(id.trim())

    override suspend fun generate(request: LLMRequest, key: ApiKey): LLMResult<LLMResponse> {
        requests += request
        return answer(request)
    }
}
