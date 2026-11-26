package ru.nyxsed.combobreaker.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import ru.nyxsed.combobreaker.core.data.importer.moxfield.MoxfieldDeckImportSource
import ru.nyxsed.combobreaker.core.data.importer.text.TextDeckImportSource
import ru.nyxsed.combobreaker.core.domain.integration.DeckImportSource

/** Registered deck import sources. A new source is one more `@Binds @IntoSet` line. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ImportModule {

    @Binds
    @IntoSet
    abstract fun bindTextSource(impl: TextDeckImportSource): DeckImportSource

    @Binds
    @IntoSet
    abstract fun bindMoxfieldSource(impl: MoxfieldDeckImportSource): DeckImportSource
}
