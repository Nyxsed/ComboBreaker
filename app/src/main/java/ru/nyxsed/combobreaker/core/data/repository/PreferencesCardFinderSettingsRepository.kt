package ru.nyxsed.combobreaker.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.CardFinderSettingsRepository
import java.io.IOException
import javax.inject.Inject

/** [CardFinderSettingsRepository] in the app's Preferences DataStore. */
class PreferencesCardFinderSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : CardFinderSettingsRepository {

    override val sameFormatOnly: Flow<Boolean> = dataStore.data
        // An unreadable file gives the default instead of failing the search.
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it[SAME_FORMAT_ONLY] ?: false }

    override suspend fun setSameFormatOnly(enabled: Boolean): AppResult<Unit> = localCall {
        dataStore.edit { it[SAME_FORMAT_ONLY] = enabled }
        Unit
    }

    private companion object {
        /** Persisted on the device: do not rename it. */
        val SAME_FORMAT_ONLY = booleanPreferencesKey("card_finder_same_format_only")
    }
}
