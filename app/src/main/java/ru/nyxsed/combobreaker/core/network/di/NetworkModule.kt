package ru.nyxsed.combobreaker.core.network.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import ru.nyxsed.combobreaker.BuildConfig
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldApi
import ru.nyxsed.combobreaker.core.network.spellbook.CommanderSpellbookApi
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Shared network infrastructure. Each integration gets its own Retrofit service with its own
 * base URL on top of the shared [OkHttpClient] and [Json].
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
        .addInterceptor { chain ->
            // Identify the app honestly (no browser impersonation, no personal data).
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            }
        }
        .build()

    @Provides
    @Singleton
    fun provideCommanderSpellbookApi(client: OkHttpClient, json: Json): CommanderSpellbookApi =
        Retrofit.Builder()
            .baseUrl(CommanderSpellbookApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(CommanderSpellbookApi::class.java)

    @Provides
    @Singleton
    fun provideMoxfieldApi(client: OkHttpClient, json: Json): MoxfieldApi =
        Retrofit.Builder()
            .baseUrl(MoxfieldApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MoxfieldApi::class.java)

    private const val TIMEOUT_SECONDS = 30L
    private const val USER_AGENT = "ComboBreaker-Android/${BuildConfig.VERSION_NAME}"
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
