package ru.nyxsed.combobreaker.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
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
import ru.nyxsed.combobreaker.core.model.AppSettings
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

        assertEquals(AppSettings(), dataSource.settings.first())
    }

    @Test
    fun `written values are read back`() = testScope.runTest {
        val dataSource = PreferencesSettingsDataSource(createDataStore())

        dataSource.setThemeMode(ThemeMode.LIGHT)
        dataSource.setUseDynamicColor(false)

        assertEquals(AppSettings(themeMode = ThemeMode.LIGHT, useDynamicColor = false), dataSource.settings.first())
    }

    @Test
    fun `unknown stored theme falls back to default`() = testScope.runTest {
        val dataStore = createDataStore()
        dataStore.edit { it[stringPreferencesKey("theme_mode")] = "NEON" }

        assertEquals(ThemeMode.SYSTEM, PreferencesSettingsDataSource(dataStore).settings.first().themeMode)
    }
}
