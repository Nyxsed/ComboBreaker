package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.MutableStateFlow
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.background.WishlistScanNotice
import ru.nyxsed.combobreaker.core.domain.background.WishlistScanNotifier
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.ThemeMode

/** Settings in memory for tests. */
class FakeSettingsDataSource : SettingsDataSource {
    override val settings = MutableStateFlow(AppThemeSettings())
    override val libraryFormat = MutableStateFlow<DeckFormat?>(null)
    override val backgroundRefreshEnabled = MutableStateFlow(true)
    override val wishlistPriceNotificationsEnabled = MutableStateFlow(true)
    override val wishlistPriceDropThresholdPercent = MutableStateFlow(25)

    override suspend fun setTheme(theme: AppTheme) {
        settings.value = settings.value.copy(theme = theme)
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        settings.value = settings.value.copy(themeMode = mode)
    }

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

/** Remembers the wish list scan notices the use cases sent. */
class FakeWishlistScanNotifier : WishlistScanNotifier {
    val notices = mutableListOf<WishlistScanNotice>()

    override fun notify(notice: WishlistScanNotice) {
        notices += notice
    }
}
