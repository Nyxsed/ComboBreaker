package ru.nyxsed.combobreaker.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.datastore.di.SettingsDataSourceModule
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.ThemeMode
import javax.inject.Singleton

/** The appearance settings of UI tests, in memory. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [SettingsDataSourceModule::class])
object TestAppearanceModule {

    @Provides
    @Singleton
    fun provideSettingsDataSource(): SettingsDataSource = object : SettingsDataSource {
        override val settings = MutableStateFlow(AppThemeSettings())
        override val libraryFormat = MutableStateFlow<DeckFormat?>(null)
        override val backgroundRefreshEnabled = MutableStateFlow(true)
        override val wishlistPriceNotificationsEnabled = MutableStateFlow(true)
        override val wishlistPriceDropThresholdPercent = MutableStateFlow(25)

        override suspend fun setTheme(theme: AppTheme) = settings.update { it.copy(theme = theme) }

        override suspend fun setThemeMode(mode: ThemeMode) = settings.update { it.copy(themeMode = mode) }

        override suspend fun setLibraryFormat(format: DeckFormat?) {
            libraryFormat.value = format
        }

        override suspend fun setBackgroundRefreshEnabled(enabled: Boolean) {
            backgroundRefreshEnabled.value = enabled
        }

        override suspend fun setWishlistPriceNotificationsEnabled(enabled: Boolean) {
            wishlistPriceNotificationsEnabled.value = enabled
        }

        override suspend fun setWishlistPriceDropThresholdPercent(percent: Int) {
            wishlistPriceDropThresholdPercent.value = percent.coerceIn(1, 100)
        }
    }
}
