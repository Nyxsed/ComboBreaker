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

    /** Whether prices and card data are refreshed in the background about once a day. */
    val backgroundRefreshEnabled: Flow<Boolean>

    /** Whether a new lowest price of a wish list card is reported as a notification. */
    val wishlistPriceNotificationsEnabled: Flow<Boolean>

    suspend fun setTheme(theme: AppTheme)

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setLibraryFormat(format: DeckFormat?)

    suspend fun setBackgroundRefreshEnabled(enabled: Boolean)

    suspend fun setWishlistPriceNotificationsEnabled(enabled: Boolean)
}
