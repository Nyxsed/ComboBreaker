package ru.nyxsed.combobreaker.feature.sideboardassistant.data.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.DeepSeekProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.GeminiProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.OpenCodeProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.OpenRouterProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.llmHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository.OfflineAiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository.PreferencesAiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.security.AndroidKeystoreCipher
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.security.EncryptedApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LLMProviders
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AssistantDataModule {

    @Binds
    @Singleton
    abstract fun bindAiMatchupRepository(impl: OfflineAiMatchupRepository): AiMatchupRepository
}

/** Separate from the other bindings so that tests never change the user's AI settings. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AiSettingsModule {

    @Binds
    @Singleton
    abstract fun bindAiSettingsRepository(impl: PreferencesAiSettingsRepository): AiSettingsRepository
}

/** Separate from the other bindings so that tests can replace the key store. */
@Module
@InstallIn(SingletonComponent::class)
object ApiKeyStoreModule {

    @Provides
    @Singleton
    fun provideApiKeyStore(@ApplicationContext context: Context): ApiKeyStore =
        EncryptedApiKeyStore({ context.noBackupFilesDir }, AndroidKeystoreCipher())
}

/** Separate from the other bindings so that tests never reach the real services. */
@Module
@InstallIn(SingletonComponent::class)
object LlmProviderModule {

    @Provides
    @Singleton
    fun provideLlmProviders(shared: OkHttpClient): LLMProviders {
        val client = llmHttpClient(shared)
        return LLMProviders(
            listOf(
                GeminiProvider(client),
                OpenRouterProvider(client),
                DeepSeekProvider(client),
                OpenCodeProvider(client),
            ),
        )
    }
}
