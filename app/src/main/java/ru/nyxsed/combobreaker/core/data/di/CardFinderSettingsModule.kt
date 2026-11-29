package ru.nyxsed.combobreaker.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.data.repository.PreferencesCardFinderSettingsRepository
import ru.nyxsed.combobreaker.core.domain.repository.CardFinderSettingsRepository
import javax.inject.Singleton

/** Separate from [DataModule] so that tests never change the user's choice. */
@Module
@InstallIn(SingletonComponent::class)
abstract class CardFinderSettingsModule {

    @Binds
    @Singleton
    abstract fun bindCardFinderSettings(impl: PreferencesCardFinderSettingsRepository): CardFinderSettingsRepository
}
