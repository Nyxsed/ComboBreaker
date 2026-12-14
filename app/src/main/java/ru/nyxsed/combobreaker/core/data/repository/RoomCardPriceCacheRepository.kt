package ru.nyxsed.combobreaker.core.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.CardPriceRangeEntity
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.price.PriceRange
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import javax.inject.Inject

/** [CardPriceCacheRepository] kept in the local Room database. */
class RoomCardPriceCacheRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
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

    override suspend fun saveRanges(cardName: String, ranges: CardPriceRanges?): AppResult<Unit> =
        localCall {
            val key = key(cardName)
            // Nothing to show is not a price: the row would only make the card look priced.
            if (ranges == null || (ranges.nonfoil == null && ranges.foil == null)) {
                dao.delete(key)
            } else {
                dao.upsert(ranges.toEntity(key))
            }
        }

    private fun key(cardName: String): String = CardNames.identityKey(cardName)

    private fun CardPriceRangeEntity.toRanges(): CardPriceRanges? {
        val nonfoil = range(nonfoilMin, nonfoilMax)
        val foil = range(foilMin, foilMax)
        return if (nonfoil == null && foil == null) null else CardPriceRanges(nonfoil, foil)
    }

    private fun range(min: Int?, max: Int?): PriceRange? =
        if (min != null && max != null) PriceRange(min, max) else null

    private fun CardPriceRanges.toEntity(key: String) = CardPriceRangeEntity(
        cardKey = key,
        nonfoilMin = nonfoil?.min,
        nonfoilMax = nonfoil?.max,
        foilMin = foil?.min,
        foilMax = foil?.max,
    )
}
