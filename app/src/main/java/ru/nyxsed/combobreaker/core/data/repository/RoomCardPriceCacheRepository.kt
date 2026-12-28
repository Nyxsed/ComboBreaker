package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.CardPriceRangeEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistPriceHistoryEntity
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceHistoryPoint
import ru.nyxsed.combobreaker.core.domain.price.CardPriceInfo
import ru.nyxsed.combobreaker.core.domain.price.CardPriceOffer
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.price.PriceRange
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** [CardPriceCacheRepository] kept in the local Room database. */
class RoomCardPriceCacheRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
    private val clock: Clock,
) : CardPriceCacheRepository {

    private val dao = db.cardPriceDao()

    override fun observeRanges(cardName: String): Flow<CardPriceRanges?> =
        dao.observe(key(cardName))
            .map { it?.toRanges() }
            .mapLocalErrors()

    override fun observeAllRanges(): Flow<Map<String, CardPriceRanges>> =
        dao.observeAll()
            .map { rows ->
                rows.mapNotNull { row -> row.toRanges()?.let { row.cardKey to it } }.toMap()
            }
            .mapLocalErrors()

    override suspend fun info(): AppResult<Map<String, CardPriceInfo>> = localCall {
        dao.getAll().associate { row -> row.cardKey to CardPriceInfo(row.fetchedAt, row.source) }
    }

    override suspend fun saveRanges(
        cardName: String,
        ranges: CardPriceRanges?,
        source: String?,
    ): AppResult<Unit> = localCall {
        val key = key(cardName)
        val now = clock.instant()
        db.withTransaction {
            // Nothing to show is not a price: the row would only make the card look priced.
            if (ranges == null || (ranges.nonfoil == null && ranges.foil == null && ranges.bestOffer == null)) {
                dao.delete(key)
            } else {
                val entity = ranges.toEntity(key, source, now)
                dao.upsert(entity)
                // Price history is kept for wish list cards only; leaving the list clears it.
                if (db.wishlistDao().existsByName(cardName.trim())) {
                    dao.insertHistory(entity.toHistory())
                    dao.trimHistory(key, HISTORY_POINTS_PER_CARD)
                }
            }
        }
    }

    override fun observeHistory(cardName: String): Flow<List<CardPriceHistoryPoint>> =
        dao.observeHistory(key(cardName))
            .map { rows -> rows.mapNotNull { it.toHistoryPoint() } }
            .mapLocalErrors()

    override suspend fun history(cardName: String): AppResult<List<CardPriceHistoryPoint>> = localCall {
        dao.history(key(cardName)).mapNotNull { it.toHistoryPoint() }
    }

    private fun key(cardName: String): String = CardNames.identityKey(cardName)

    private fun CardPriceRangeEntity.toRanges(): CardPriceRanges? {
        val nonfoil = range(nonfoilMin, nonfoilMax)
        val foil = range(foilMin, foilMax)
        val best = bestOffer(bestPrice, bestSeller, bestUrl)
        if (nonfoil == null && foil == null && best == null) return null
        return CardPriceRanges(nonfoil, foil, best)
    }

    private fun WishlistPriceHistoryEntity.toHistoryPoint(): CardPriceHistoryPoint? {
        val nonfoil = range(nonfoilMin, nonfoilMax)
        val foil = range(foilMin, foilMax)
        val best = bestOffer(bestPrice, bestSeller, bestUrl)
        if (nonfoil == null && foil == null && best == null) return null
        return CardPriceHistoryPoint(recordedAt, CardPriceRanges(nonfoil, foil, best), source)
    }

    private fun bestOffer(price: Int?, seller: String?, url: String?): CardPriceOffer? =
        price?.let { CardPriceOffer(it, seller, url) }

    private fun range(min: Int?, max: Int?): PriceRange? =
        if (min != null && max != null) PriceRange(min, max) else null

    private fun CardPriceRanges.toEntity(key: String, source: String?, now: Instant) = CardPriceRangeEntity(
        cardKey = key,
        nonfoilMin = nonfoil?.min,
        nonfoilMax = nonfoil?.max,
        foilMin = foil?.min,
        foilMax = foil?.max,
        fetchedAt = now,
        source = source,
        bestPrice = bestOffer?.price,
        bestSeller = bestOffer?.seller,
        bestUrl = bestOffer?.url,
    )

    private fun CardPriceRangeEntity.toHistory() = WishlistPriceHistoryEntity(
        cardKey = cardKey,
        recordedAt = checkNotNull(fetchedAt),
        nonfoilMin = nonfoilMin,
        nonfoilMax = nonfoilMax,
        foilMin = foilMin,
        foilMax = foilMax,
        source = source,
        bestPrice = bestPrice,
        bestSeller = bestSeller,
        bestUrl = bestUrl,
    )

    private companion object {
        /** Older points are dropped; the history stays small even after years of daily scans. */
        const val HISTORY_POINTS_PER_CARD = 100
    }
}
