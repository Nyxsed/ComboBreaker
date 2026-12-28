package ru.nyxsed.combobreaker.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.ThemeMode
import java.io.IOException
import javax.inject.Inject

/**
 * [SettingsDataSource] backed by Preferences DataStore.
 * Unreadable file or unknown stored values fall back to defaults instead of failing the app.
 */
class PreferencesSettingsDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsDataSource {

    override val settings: Flow<AppThemeSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            val defaults = AppThemeSettings()
            AppThemeSettings(
                theme = prefs[Keys.THEME]
                    ?.let { stored -> AppTheme.entries.firstOrNull { it.name == stored } }
                    ?: defaults.theme,
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { stored -> ThemeMode.entries.firstOrNull { it.name == stored } }
                    ?: defaults.themeMode,
            )
        }

    override suspend fun setTheme(theme: AppTheme) {
        dataStore.edit { it[Keys.THEME] = theme.name }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override val libraryFormat: Flow<DeckFormat?> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            prefs[Keys.LIBRARY_FORMAT]?.let { stored ->
                DeckFormat.entries.firstOrNull { it.name == stored }
            }
        }

    override suspend fun setLibraryFormat(format: DeckFormat?) {
        dataStore.edit { prefs ->
            if (format == null) prefs.remove(Keys.LIBRARY_FORMAT) else prefs[Keys.LIBRARY_FORMAT] = format.name
        }
    }

    override val backgroundRefreshEnabled: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs[Keys.BACKGROUND_REFRESH] ?: true }

    override suspend fun setBackgroundRefreshEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BACKGROUND_REFRESH] = enabled }
    }

    override val wishlistPriceNotificationsEnabled: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs[Keys.WISHLIST_PRICE_NOTIFICATIONS] ?: true }

    override suspend fun setWishlistPriceNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.WISHLIST_PRICE_NOTIFICATIONS] = enabled }
    }

    override val wishlistPriceDropThresholdPercent: Flow<Int> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> (prefs[Keys.WISHLIST_PRICE_THRESHOLD] ?: DEFAULT_PRICE_DROP_THRESHOLD).coerceIn(1, 100) }

    override suspend fun setWishlistPriceDropThresholdPercent(percent: Int) {
        dataStore.edit { it[Keys.WISHLIST_PRICE_THRESHOLD] = percent.coerceIn(1, 100) }
    }

    /** Key names are persisted on the device: do not rename them. */
    private object Keys {
        val THEME = stringPreferencesKey("app_theme")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LIBRARY_FORMAT = stringPreferencesKey("library_format")
        val BACKGROUND_REFRESH = booleanPreferencesKey("background_refresh_enabled")
        val WISHLIST_PRICE_NOTIFICATIONS = booleanPreferencesKey("wishlist_price_notifications_enabled")
        val WISHLIST_PRICE_THRESHOLD = intPreferencesKey("wishlist_price_drop_threshold_percent")
    }

    private companion object {
        const val DEFAULT_PRICE_DROP_THRESHOLD = 25
    }
}
