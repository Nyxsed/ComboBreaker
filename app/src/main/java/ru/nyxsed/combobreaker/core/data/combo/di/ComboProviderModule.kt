package ru.nyxsed.combobreaker.core.data.combo.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.data.combo.CommanderSpellbookProvider
import ru.nyxsed.combobreaker.core.domain.integration.ComboProvider

/** The combo database the app uses. In its own module so that UI tests can replace it. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ComboProviderModule {

    @Binds
    abstract fun bindComboProvider(impl: CommanderSpellbookProvider): ComboProvider
}
