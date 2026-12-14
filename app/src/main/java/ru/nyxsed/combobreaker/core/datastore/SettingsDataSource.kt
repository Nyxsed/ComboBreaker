package ru.nyxsed.combobreaker.core.datastore

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.ThemeMode

/** Local storage of small user choices: the appearance and the last opened format. */
interface SettingsDataSource {
    val settings: Flow<AppThemeSettings>

    /** The format filter of the deck library, kept between app starts; `null` for all formats. */
    val libraryFormat: Flow<DeckFormat?>

    suspend fun setTheme(theme: AppTheme)

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setLibraryFormat(format: DeckFormat?)
}
