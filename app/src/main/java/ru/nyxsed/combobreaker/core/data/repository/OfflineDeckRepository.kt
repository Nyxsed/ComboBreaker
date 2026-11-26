package ru.nyxsed.combobreaker.core.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.data.mapper.toModel
import ru.nyxsed.combobreaker.core.database.dao.DeckCardDao
import ru.nyxsed.combobreaker.core.database.dao.DeckDao
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckSummary
import javax.inject.Inject

/** [DeckRepository] working only with the local Room database. */
class OfflineDeckRepository @Inject constructor(
    private val deckDao: DeckDao,
    private val deckCardDao: DeckCardDao,
) : DeckRepository {

    override fun observeDeckSummaries(): Flow<List<DeckSummary>> =
        deckDao.observeDeckSummaries()
            .map { rows -> rows.map { it.toModel() } }
            .mapLocalErrors()

    override fun observeDeck(deckId: Long): Flow<Deck?> =
        deckDao.observeDeck(deckId)
            .map { it?.toModel() }
            .mapLocalErrors()

    override fun observeDeckCards(deckId: Long): Flow<List<DeckCard>> =
        deckCardDao.observeDeckCards(deckId)
            .map { rows -> rows.map { it.toModel() } }
            .mapLocalErrors()
}
