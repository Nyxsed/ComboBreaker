package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.data.mapper.toColorString
import ru.nyxsed.combobreaker.core.data.mapper.toLegalitiesString
import ru.nyxsed.combobreaker.core.data.mapper.toModel
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.dao.CardDao
import ru.nyxsed.combobreaker.core.database.entity.CardRulingEntity
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.repository.CardRepository
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardRuling
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** [CardRepository] working only with the local Room database. */
class OfflineCardRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
    private val clock: Clock,
) : CardRepository {

    private val cardDao = db.cardDao()

    override fun observeRulings(cardId: Long): Flow<List<CardRuling>> =
        cardDao.observeRulings(cardId)
            .map { rows -> rows.map { it.toModel() } }
            .mapLocalErrors()

    override suspend fun getCardsInDecks(): AppResult<List<Card>> = localCall {
        cardDao.getCardsInDecks().map { it.toModel() }
    }

    override suspend fun saveCardData(data: Map<Long, ImportedCardData>): AppResult<Unit> = localCall {
        db.withTransaction {
            val now = clock.instant()
            data.forEach { (cardId, cardData) -> cardDao.updateFromData(cardId, cardData, now) }
        }
    }

    override suspend fun saveRulings(cardId: Long, rulings: List<CardRuling>): AppResult<Unit> = localCall {
        db.withTransaction {
            cardDao.deleteRulings(cardId)
            cardDao.insertRulings(
                rulings.map { CardRulingEntity(cardId = cardId, source = it.source, publishedAt = it.publishedAt, comment = it.comment) },
            )
            cardDao.setRulingsSynced(cardId, clock.instant())
        }
    }
}

/**
 * Stores what a source knows of a card. The latest source with real data wins; values the source
 * lacks keep what is stored. Legalities come only from Scryfall and are stamped with [now].
 */
internal suspend fun CardDao.updateFromData(cardId: Long, data: ImportedCardData, now: Instant) {
    updateCardData(
        cardId = cardId,
        oracleId = data.oracleId,
        sourceKey = data.sourceKey,
        manaCost = data.manaCost,
        manaValue = data.manaValue,
        typeLine = data.typeLine,
        oracleText = data.oracleText,
        colors = data.colors.takeIf { it.isNotEmpty() }?.toColorString(),
        colorIdentity = data.colorIdentity.takeIf { it.isNotEmpty() }?.toColorString(),
        layout = data.layout,
        power = data.power,
        toughness = data.toughness,
        legalities = data.legalities.toLegalitiesString(),
        scryfallSyncedAt = data.legalities.takeIf { it.isNotEmpty() }?.let { now },
    )
}
