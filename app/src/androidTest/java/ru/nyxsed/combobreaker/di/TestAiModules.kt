package ru.nyxsed.combobreaker.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.di.AiSettingsModule
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.di.ApiKeyStoreModule
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.di.LlmProviderModule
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
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LLMProviders
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Singleton

/** The AI service of UI tests: answers what the test prepared. */
class TestLlmProvider : LLMProvider {
    override val type = AIProviderType.GEMINI

    val requests = CopyOnWriteArrayList<LLMRequest>()

    @Volatile
    var answer: String = ""

    override suspend fun checkConnection(key: ApiKey): LLMResult<Unit> = LLMResult.Success(Unit)

    override suspend fun listModels(key: ApiKey): LLMResult<List<LLMModel>> =
        LLMResult.Success(listOf(LLMModel("test-model"), LLMModel("test-model-large")))

    override fun unlistedModel(id: String) = LLMModel(id.trim())

    override suspend fun generate(request: LLMRequest, key: ApiKey): LLMResult<LLMResponse> {
        requests += request
        return LLMResult.Success(LLMResponse(answer, request.model))
    }
}

/** UI tests never call an AI service. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [LlmProviderModule::class])
object TestLlmProviderModule {

    @Provides
    @Singleton
    fun provideTestLlmProvider(): TestLlmProvider = TestLlmProvider()

    @Provides
    @Singleton
    fun provideLlmProviders(provider: TestLlmProvider): LLMProviders = LLMProviders(listOf(provider))
}

/** Keys live in memory, so the user's own ones are neither read nor changed. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ApiKeyStoreModule::class])
object TestApiKeyStoreModule {

    @Provides
    @Singleton
    fun provideApiKeyStore(): ApiKeyStore = object : ApiKeyStore {
        private val keys = mutableMapOf<AIProviderType, ApiKey>()
        private val stored = MutableStateFlow<Set<AIProviderType>>(emptySet())

        override val storedKeys: Flow<Set<AIProviderType>> = stored

        override suspend fun get(provider: AIProviderType): ApiKey? = keys[provider]

        override suspend fun save(provider: AIProviderType, key: ApiKey): Boolean {
            keys[provider] = key
            stored.value = keys.keys.toSet()
            return true
        }

        override suspend fun delete(provider: AIProviderType) {
            keys.remove(provider)
            stored.value = keys.keys.toSet()
        }
    }
}

/** AI settings live in memory too. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AiSettingsModule::class])
object TestAiSettingsModule {

    @Provides
    @Singleton
    fun provideAiSettingsRepository(): AiSettingsRepository = object : AiSettingsRepository {
        override val settings = MutableStateFlow(AIProviderSettings())

        override suspend fun update(change: (AIProviderSettings) -> AIProviderSettings) = settings.update(change)
    }
}
