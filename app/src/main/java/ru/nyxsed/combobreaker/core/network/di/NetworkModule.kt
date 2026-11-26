package ru.nyxsed.combobreaker.core.network.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import ru.nyxsed.combobreaker.BuildConfig
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Shared network infrastructure. Each concrete integration (Moxfield, Commander Spellbook, ...)
 * builds its own Retrofit instance with its own base URL on top of these singletons.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = NetworkJson

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
                )
            }
        }
        .build()

    private const val TIMEOUT_SECONDS = 30L
}

/**
 * JSON configuration for third-party APIs: external services may add fields at any time,
 * so unknown keys must not break parsing.
 */
internal val NetworkJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}
