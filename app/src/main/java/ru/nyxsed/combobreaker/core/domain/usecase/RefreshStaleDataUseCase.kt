package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.background.WishlistPriceDrop
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import ru.nyxsed.combobreaker.core.domain.repository.MoxfieldWishlistRepository
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** What a background run refreshed. */
data class BackgroundRefreshOutcome(
    val pricesUpdated: Int = 0,
    val cardsUpdated: Int = 0,
)

/**
 * The work of the daily background refresh: the linked Moxfield wish list (no more often than
 * once a day), the prices of the wish list cards whose saved price is missing or older than a day
 * or came from another shop, and the data of the library cards that is missing or older than a day.
 *
 * Saved results are kept card by card and batch by batch, so an interrupted run keeps its progress.
 * A limit or a lost connection stops the run and is returned as a failure for the worker to retry.
 */
class RefreshStaleDataUseCase @Inject constructor(
    private val wishlist: WishlistRepository,
    private val moxfield: MoxfieldWishlistRepository,
    private val refreshPrices: RefreshWishlistPricesUseCase,
    private val priceCache: CardPriceCacheRepository,
    private val refreshCardData: RefreshCardDataUseCase,
    private val scanAuctions: ScanWishlistAuctionsUseCase,
    private val notifyScan: NotifyWishlistScanUseCase,
    private val clock: Clock,
) {

    suspend operator fun invoke(): AppResult<BackgroundRefreshOutcome> {
        // Match Room's millisecond precision when comparing the attempt after the request.
        val now = Instant.ofEpochMilli(clock.millis())

        val linked = try {
            wishlist.source.first()
        } catch (e: AppException) {
            return AppResult.Failure(e.error)
        }
        if (linked != null && isDue(linked.lastAttemptAt, now)) {
            // A failed attempt is remembered too, so it is not repeated on every run.
            val marked = when (val result = wishlist.markSourceAttempt(now, linked)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.data
            }
            if (marked) {
                when (val fetched = moxfield.fetch(linked.url)) {
                    is AppResult.Failure -> {
                        // A broken link must not block unrelated work on the local library.
                        if (!fetched.error.isSourceUnavailable) return fetched
                    }
                    is AppResult.Success -> {
                        val applied = wishlist.applySource(
                            fetched.data.source, fetched.data.items, linked.copy(lastAttemptAt = now),
                        )
                        if (applied is AppResult.Failure) return applied
                    }
                }
            }
        }

        val items = try {
            wishlist.items.first()
        } catch (e: AppException) {
            return AppResult.Failure(e.error)
        }
        val infos = when (val result = priceCache.info()) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }
        val cutoff = now.minus(REFRESH_TTL)
        val staleNames = items.map { it.name }.filter { name ->
            val info = infos[CardNames.identityKey(name)]
            info == null ||
                info.fetchedAt == null ||
                info.source != refreshPrices.sourceName ||
                info.fetchedAt.isBefore(cutoff)
        }

        var pricesUpdated = 0
        var priceDrops = emptyList<WishlistPriceDrop>()
        if (staleNames.isNotEmpty()) {
            val update = refreshPrices(staleNames)
            pricesUpdated = update.updated
            priceDrops = update.priceDrops
            // Network problems and limits leave work for the next run. What was found before
            // stopping is still reported once.
            update.retryError?.let { error ->
                notifyScan(priceDrops = priceDrops)
                return AppResult.Failure(error)
            }
        }

        // Active auctions are checked once a day too; new lots are reported in the same summary
        // as the price drops of this run.
        val auctions = scanAuctions()
        val newAuctions = (auctions as? AppResult.Success)?.data.orEmpty()
        notifyScan(priceDrops = priceDrops, auctions = newAuctions)
        if (auctions is AppResult.Failure) return auctions

        val cards = when (val result = refreshCardData.refreshStaleLibrary(now, REFRESH_TTL)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }
        return AppResult.Success(BackgroundRefreshOutcome(pricesUpdated = pricesUpdated, cardsUpdated = cards.updated))
    }

    private fun isDue(lastAttemptAt: Instant?, now: Instant): Boolean =
        lastAttemptAt == null || Duration.between(lastAttemptAt, now) >= REFRESH_TTL

    private val AppError.isSourceUnavailable: Boolean
        get() = this == AppError.DeckNotAvailable || this == AppError.NotAWishlist ||
            this == AppError.UnsupportedLink || (this is AppError.Remote && httpCode in setOf(401, 403, 404, 410))

    companion object {
        val REFRESH_TTL: Duration = Duration.ofHours(24)
    }
}
