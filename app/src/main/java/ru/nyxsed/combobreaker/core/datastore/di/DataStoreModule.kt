package ru.nyxsed.combobreaker.core.datastore.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.datastore.PreferencesSettingsDataSource
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import javax.inject.Singleton

/**
 * Process-wide DataStore instance. DataStore forbids two active instances for one file; the
 * top-level delegate guarantees a single instance even if the DI graph is recreated (e.g. in tests).
 */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "app_settings",
    // A corrupted file is replaced with defaults instead of failing on every read.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.settingsDataStore
}

/** Separate from the DataStore so that tests never change the user's appearance. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsDataSourceModule {

    @Binds
    abstract fun bindSettingsDataSource(impl: PreferencesSettingsDataSource): SettingsDataSource
}
