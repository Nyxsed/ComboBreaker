package ru.nyxsed.combobreaker.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.ThemeMode
import java.io.File

/**
 * Works against a real Preferences DataStore file in a temporary folder. Runs with Robolectric:
 * in a plain JVM test `SDK_INT` is 0 and DataStore replaces its file with `renameTo`, which fails
 * on Windows when the file exists.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PreferencesSettingsDataSourceTest {

    @get:Rule
    val tmp: TemporaryFolder = TemporaryFolder.builder().assureDeletion().build()

    private val testScope = TestScope(UnconfinedTestDispatcher())

    private fun TestScope.createDataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = backgroundScope) {
            // Not created in advance: on Windows DataStore cannot always rename over an existing file.
            File(tmp.root, "settings_test.preferences_pb")
        }

    @Test
    fun `defaults are returned when nothing is stored`() = testScope.runTest {
        val dataSource = PreferencesSettingsDataSource(createDataStore())

        assertEquals(AppThemeSettings(), dataSource.settings.first())
    }

    @Test
    fun `written values are read back`() = testScope.runTest {
        val dataSource = PreferencesSettingsDataSource(createDataStore())

        dataSource.setThemeMode(ThemeMode.LIGHT)
        dataSource.setTheme(AppTheme.STARDUST)

        assertEquals(AppThemeSettings(AppTheme.STARDUST, ThemeMode.LIGHT), dataSource.settings.first())
    }

    @Test
    fun `the last library format is restored and can be cleared`() = testScope.runTest {
        val dataStore = createDataStore()
        PreferencesSettingsDataSource(dataStore).setLibraryFormat(DeckFormat.COMMANDER)
        assertEquals(DeckFormat.COMMANDER, PreferencesSettingsDataSource(dataStore).libraryFormat.first())

        PreferencesSettingsDataSource(dataStore).setLibraryFormat(null)
        assertEquals(null, PreferencesSettingsDataSource(dataStore).libraryFormat.first())
    }

    @Test
    fun `every theme is restored by a new instance`() = testScope.runTest {
        val dataStore = createDataStore()
        AppTheme.entries.forEach { theme ->
            PreferencesSettingsDataSource(dataStore).setTheme(theme)

            // As after a restart: nothing is kept in memory by the data source.
            assertEquals(theme, PreferencesSettingsDataSource(dataStore).settings.first().theme)
        }
    }

    @Test
    fun `background refresh is on by default and can be turned off`() = testScope.runTest {
        val dataStore = createDataStore()
        val dataSource = PreferencesSettingsDataSource(dataStore)
        assertEquals(true, dataSource.backgroundRefreshEnabled.first())

        dataSource.setBackgroundRefreshEnabled(false)
        assertEquals(false, PreferencesSettingsDataSource(dataStore).backgroundRefreshEnabled.first())
    }

    @Test
    fun `price notifications are on by default and can be turned off`() = testScope.runTest {
        val dataStore = createDataStore()
        val dataSource = PreferencesSettingsDataSource(dataStore)
        assertEquals(true, dataSource.wishlistPriceNotificationsEnabled.first())

        dataSource.setWishlistPriceNotificationsEnabled(false)
        assertEquals(false, PreferencesSettingsDataSource(dataStore).wishlistPriceNotificationsEnabled.first())
    }

    @Test
    fun `price drop threshold is 25 percent by default and is clamped`() = testScope.runTest {
        val dataStore = createDataStore()
        val dataSource = PreferencesSettingsDataSource(dataStore)
        assertEquals(25, dataSource.wishlistPriceDropThresholdPercent.first())

        dataSource.setWishlistPriceDropThresholdPercent(10)
        assertEquals(10, PreferencesSettingsDataSource(dataStore).wishlistPriceDropThresholdPercent.first())

        dataSource.setWishlistPriceDropThresholdPercent(500)
        assertEquals(100, PreferencesSettingsDataSource(dataStore).wishlistPriceDropThresholdPercent.first())
        dataSource.setWishlistPriceDropThresholdPercent(0)
        assertEquals(1, PreferencesSettingsDataSource(dataStore).wishlistPriceDropThresholdPercent.first())
    }

    @Test
    fun `settings of the previous version are read, the wallpaper option is ignored`() = testScope.runTest {
        val dataStore = createDataStore()
        dataStore.edit {
            it[stringPreferencesKey("theme_mode")] = "DARK"
            it[booleanPreferencesKey("use_dynamic_color")] = true
        }

        assertEquals(
            AppThemeSettings(AppTheme.MOXFIELD, ThemeMode.DARK),
            PreferencesSettingsDataSource(dataStore).settings.first(),
        )
    }

    @Test
    fun `unknown stored theme falls back to default`() = testScope.runTest {
        val dataStore = createDataStore()
        dataStore.edit {
            it[stringPreferencesKey("theme_mode")] = "NEON"
            it[stringPreferencesKey("app_theme")] = "VAPORWAVE"
        }

        assertEquals(AppThemeSettings(), PreferencesSettingsDataSource(dataStore).settings.first())
    }
}
