package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.data.mapper.toDecklists
import ru.nyxsed.combobreaker.core.data.mapper.toEmbedded
import ru.nyxsed.combobreaker.core.data.mapper.toModel
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.CardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.Decklist
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import java.time.Clock
import javax.inject.Inject

/** [DeckRepository] working only with the local Room database. */
class OfflineDeckRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
    private val clock: Clock,
    private val faceCardSelector: DeckFaceCardSelector,
) : DeckRepository {

    private val deckDao = db.deckDao()
    private val deckCardDao = db.deckCardDao()
    private val cardDao = db.cardDao()

    override fun observeDeckSummaries(): Flow<List<DeckSummary>> =
        combine(deckDao.observeDeckSummaries(), deckDao.observeFaceRows()) { rows, faces ->
            val facesByDeck = faces.groupBy { it.deckId }
            rows.map { row -> row.toModel(facesByDeck[row.deck.id].orEmpty()) }
        }
            .mapLocalErrors()

    override fun observeDeck(deckId: Long): Flow<Deck?> =
        deckDao.observeDeck(deckId)
            .map { it?.toModel() }
            .mapLocalErrors()

    override fun observeDecklists(boards: Set<DeckBoard>): Flow<List<Decklist>> =
        deckCardDao.observeDecklistRows(boards)
            .map { rows -> rows.toDecklists() }
            .mapLocalErrors()

    override fun observeDeckCards(deckId: Long): Flow<List<DeckCard>> =
        deckCardDao.observeDeckCards(deckId)
            .map { rows -> rows.map { it.toModel() } }
            .mapLocalErrors()

    override suspend fun createDeck(content: DeckContent): AppResult<Long> = localCall {
        val name = content.name ?: throw AppException(AppError.DeckNameRequired)
        db.withTransaction {
            val now = clock.instant()
            val deckId = deckDao.insert(
                DeckEntity(
                    name = name,
                    format = content.format ?: DeckFormat.OTHER,
                    description = content.description,
                    source = content.source.toEmbedded(),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            insertCards(deckId, content.cards)
            updateFaceCards(deckId)
            deckId
        }
    }

    override suspend fun updateDeckContent(deckId: Long, content: DeckContent): AppResult<Unit> = localCall {
        db.withTransaction {
            val existing = deckDao.getDeck(deckId) ?: throw AppException(AppError.NotFound)
            deckDao.update(
                existing.copy(
                    name = content.name ?: existing.name,
                    format = content.format ?: existing.format,
                    description = content.description,
                    source = content.source.toEmbedded(),
                    updatedAt = clock.instant(),
                    // notes and createdAt are kept as they are.
                ),
            )
            val protected = protectedCards(deckId, content.replacedBoards)
            if (content.replacedBoards.isNotEmpty()) {
                deckCardDao.deleteBoards(deckId, content.replacedBoards)
            }
            insertCards(deckId, content.cards.filter { it.board in content.replacedBoards }, protected)
            updateFaceCards(deckId)
        }
    }

    override suspend fun updateDeckCards(
        deckId: Long,
        cards: List<ImportedDeckCard>,
        replacedBoards: Set<DeckBoard>,
    ): AppResult<Unit> = localCall {
        db.withTransaction {
            val existing = deckDao.getDeck(deckId) ?: throw AppException(AppError.NotFound)
            deckDao.update(existing.copy(updatedAt = clock.instant()))
            val protected = protectedCards(deckId, replacedBoards)
            deckCardDao.deleteBoards(deckId, replacedBoards)
            insertCards(deckId, cards.filter { it.board in replacedBoards }, protected)
            updateFaceCards(deckId)
        }
    }

    override suspend fun deleteDeck(deckId: Long): AppResult<Unit> = localCall {
        if (deckDao.delete(deckId) == 0) throw AppException(AppError.NotFound)
    }

    override suspend fun updateNotes(deckId: Long, notes: String?): AppResult<Unit> = localCall {
        if (deckDao.updateNotes(deckId, notes?.takeIf { it.isNotBlank() }) == 0) {
            throw AppException(AppError.NotFound)
        }
    }

    override suspend fun setFaceCard(deckId: Long, cardId: Long?): AppResult<Unit> = localCall {
        db.withTransaction {
            deckDao.getDeck(deckId) ?: throw AppException(AppError.NotFound)
            val cards = deckCardDao.getDeckCards(deckId).map { it.toModel() }
            if (cardId == null) {
                val selected = faceCardSelector.select(cards, current = emptyList())
                deckDao.setFaceCards(deckId, selected.getOrNull(0), selected.getOrNull(1))
            } else {
                if (cards.none { it.card.id == cardId && DeckFaceCardSelector.isCandidate(it) }) {
                    throw AppException(AppError.NotFound)
                }
                deckDao.setFaceCards(deckId, cardId, null)
            }
        }
    }

    override suspend fun assignMissingFaceCards(): AppResult<Unit> = localCall {
        db.withTransaction {
            deckDao.getDeckIdsWithoutFace().forEach { updateFaceCards(it) }
        }
    }

    /** Must be called inside a transaction, after the cards of the deck are saved. */
    private suspend fun updateFaceCards(deckId: Long) {
        val deck = deckDao.getDeck(deckId) ?: return
        val current = deck.toModel().faceCardIds
        val selected = faceCardSelector.select(deckCardDao.getDeckCards(deckId).map { it.toModel() }, current)
        if (selected != current) {
            deckDao.setFaceCards(deckId, selected.getOrNull(0), selected.getOrNull(1))
        }
    }

    /** Must be called inside a transaction, before the rows of [boards] are deleted. */
    private suspend fun protectedCards(deckId: Long, boards: Set<DeckBoard>): Set<Pair<Long, DeckBoard>> =
        deckCardDao.getDeckCards(deckId)
            .filter { it.isProtected && it.board in boards }
            .map { it.card.id to it.board }
            .toSet()

    /**
     * Must be called inside a transaction. Cards are shared by name and created on demand.
     *
     * @param protected cards a sideboard plan may never take out, as stored before an import
     *   replaced them; an import does not know the choice and must not clear it.
     */
    private suspend fun insertCards(
        deckId: Long,
        cards: List<ImportedDeckCard>,
        protected: Set<Pair<Long, DeckBoard>> = emptySet(),
    ) {
        val entities = cards.map { imported ->
            val cardId = resolveCardId(imported)
            DeckCardEntity(
                deckId = deckId,
                cardId = cardId,
                board = imported.board,
                quantity = imported.quantity,
                isProtected = imported.isProtected ?: ((cardId to imported.board) in protected),
                printing = imported.printing.toEmbedded(),
            )
        }
        deckCardDao.upsert(entities)
    }

    private suspend fun resolveCardId(imported: ImportedDeckCard): Long {
        val name = imported.cardName.trim()
        val cardId = cardDao.getByName(name)?.id
            ?: cardDao.insertOrIgnore(CardEntity(name = name)).takeIf { it > 0 }
            ?: cardDao.getByName(name)?.id
            ?: throw AppException(AppError.Storage)
        imported.cardData?.let { data ->
            // The latest source with real data wins; missing values keep what is stored.
            cardDao.updateFromData(cardId, data, clock.instant())
        }
        return cardId
    }
}
