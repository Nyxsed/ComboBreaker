package ru.nyxsed.combobreaker.core.domain.repository

import ru.nyxsed.combobreaker.core.domain.error.AppResult

/** A pair of a lot and a wish list card that has already been reported as seen. */
data class SeenAuctionMatch(
    val auctionId: String,
    val cardKey: String,
    val seenAt: Long,
)

/**
 * Remembers which active auction lots were already reported for which wish list cards, so the
 * same lot is announced only once. Rows are replaced by every successful scan: lots that ended
 * and cards that left the wish list disappear.
 */
interface WishlistAuctionRepository {
    suspend fun seen(): AppResult<List<SeenAuctionMatch>>

    /** Replaces the whole remembered set with [matches]. */
    suspend fun replaceSeen(matches: List<SeenAuctionMatch>): AppResult<Unit>
}
