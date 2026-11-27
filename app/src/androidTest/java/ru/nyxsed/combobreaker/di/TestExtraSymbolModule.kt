package ru.nyxsed.combobreaker.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import ru.nyxsed.combobreaker.core.data.symbol.di.ExtraSymbolModule
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbol
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbolSource
import javax.inject.Singleton

/** UI tests of the app never ask Scryfall for symbols: unknown notations stay as written. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ExtraSymbolModule::class])
object TestExtraSymbolModule {

    @Provides
    @Singleton
    fun provideExtraSymbolSource(): ExtraSymbolSource = object : ExtraSymbolSource {
        override suspend fun load(key: String): ExtraSymbol? = null
        override suspend fun discard(key: String) = Unit
    }
}
