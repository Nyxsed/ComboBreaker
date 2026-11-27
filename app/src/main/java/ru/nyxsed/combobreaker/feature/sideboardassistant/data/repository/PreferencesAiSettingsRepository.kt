package ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiSettingsRepository
import java.io.IOException
import javax.inject.Inject

/**
 * [AiSettingsRepository] in the app's Preferences DataStore, as one JSON value. Unreadable
 * settings fall back to the defaults, in which the API mode is off.
 */
class PreferencesAiSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : AiSettingsRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override val settings: Flow<AIProviderSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { decode(it[KEY]) }
        .distinctUntilChanged()

    override suspend fun update(change: (AIProviderSettings) -> AIProviderSettings) {
        dataStore.edit { it[KEY] = json.encodeToString(AIProviderSettings.serializer(), change(decode(it[KEY]))) }
    }

    private fun decode(stored: String?): AIProviderSettings = try {
        stored?.let { json.decodeFromString(AIProviderSettings.serializer(), it) } ?: AIProviderSettings()
    } catch (_: SerializationException) {
        AIProviderSettings()
    } catch (_: IllegalArgumentException) {
        AIProviderSettings()
    }

    private companion object {
        /** Persisted on the device: do not rename. */
        val KEY = stringPreferencesKey("ai_provider_settings")
    }
}
