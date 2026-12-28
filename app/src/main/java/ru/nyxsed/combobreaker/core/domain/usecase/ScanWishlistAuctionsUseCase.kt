package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.background.WishlistAuctionMatch
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.price.matchesCard
import ru.nyxsed.combobreaker.core.domain.repository.SeenAuctionMatch
import ru.nyxsed.combobreaker.core.domain.repository.WishlistAuctionRepository
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import java.time.Clock
import javax.inject.Inject

/**
 * Reads the active auction lots of the shop and returns the lots that match the wish list and
 * were not reported before. Every successful scan replaces the remembered matches, so lots that
 * ended or cards that left the wish list are forgotten.
 */
class ScanWishlistAuctionsUseCase @Inject constructor(
    private val source: CardPriceSource,
    private val wishlist: WishlistRepository,
    private val seenRepository: WishlistAuctionRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(): AppResult<List<WishlistAuctionMatch>> {
        val items = try {
            wishlist.items.first()
        } catch (e: AppException) {
            return AppResult.Failure(e.error)
        }
        if (items.isEmpty()) {
            seenRepository.replaceSeen(emptyList())
            return AppResult.Success(emptyList())
        }
        val lots = when (val result = source.findActiveAuctions()) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }
        val matches = lots.flatMap { lot ->
            items.mapNotNull { item ->
                if (lot.matchesCard(item.name)) WishlistAuctionMatch(item.name, lot) else null
            }
        }.distinctBy { it.lot.id to CardNames.identityKey(it.cardName) }

        val previous = when (val result = seenRepository.seen()) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }.associate { (it.auctionId to it.cardKey) to it.seenAt }

        val now = clock.millis()
        val fresh = matches.filter { match ->
            val key = match.lot.id to CardNames.identityKey(match.cardName)
            key !in previous
        }
        val rows = matches.map { match ->
            val key = match.lot.id to CardNames.identityKey(match.cardName)
            SeenAuctionMatch(match.lot.id, key.second, previous[key] ?: now)
        }
        when (val replaced = seenRepository.replaceSeen(rows)) {
            is AppResult.Failure -> return replaced
            is AppResult.Success -> Unit
        }
        return AppResult.Success(fresh)
    }
}
