package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.background.WishlistAuctionMatch
import ru.nyxsed.combobreaker.core.domain.background.WishlistPriceDrop
import ru.nyxsed.combobreaker.core.domain.background.WishlistScanNotice
import ru.nyxsed.combobreaker.core.domain.background.WishlistScanNotifier
import javax.inject.Inject

/** Sends one summary notification for all changes found by one wish list scan. */
class NotifyWishlistScanUseCase @Inject constructor(
    private val settings: SettingsDataSource,
    private val notifier: WishlistScanNotifier,
) {
    suspend operator fun invoke(
        priceDrops: List<WishlistPriceDrop> = emptyList(),
        auctions: List<WishlistAuctionMatch> = emptyList(),
    ) {
        if (priceDrops.isEmpty() && auctions.isEmpty()) return
        val enabled = runCatching { settings.wishlistPriceNotificationsEnabled.first() }.getOrDefault(false)
        if (enabled) notifier.notify(WishlistScanNotice(priceDrops, auctions))
    }
}
