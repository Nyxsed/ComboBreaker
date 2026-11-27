package ru.nyxsed.combobreaker.core.data.symbol.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import ru.nyxsed.combobreaker.core.data.symbol.CachedExtraSymbolSource
import ru.nyxsed.combobreaker.core.data.symbol.ScryfallSymbolProvider
import ru.nyxsed.combobreaker.core.data.symbol.SymbolCache
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbolSource
import java.io.File
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ExtraSymbolModule {

    @Provides
    @Singleton
    fun provideExtraSymbolSource(
        @ApplicationContext context: Context,
        client: OkHttpClient,
        json: Json,
        clock: Clock,
    ): ExtraSymbolSource = CachedExtraSymbolSource(
        cache = SymbolCache(File(context.filesDir, DIRECTORY)),
        provider = ScryfallSymbolProvider(client, json),
        clock = clock,
    )

    private const val DIRECTORY = "mana_symbols"
}
