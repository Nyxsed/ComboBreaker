package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.ComboMatchEntity
import ru.nyxsed.combobreaker.core.database.entity.ComboSearchEntity
import ru.nyxsed.combobreaker.core.database.entity.ComboSearchWithMatches
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.ComboRepository
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.MissingPieces
import ru.nyxsed.combobreaker.core.model.SavedComboSearch
import javax.inject.Inject

/** [ComboRepository] caching searches in Room. */
class OfflineComboRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
) : ComboRepository {

    private val dao = db.comboDao()

    @Serializable
    private data class Payload(val combo: Combo, val missing: MissingPieces)

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeSearch(deckId: Long): Flow<SavedComboSearch?> =
        dao.observeSearch(deckId)
            .map { it?.toModel() }
            // Decoding a few thousand combos must not happen on the main thread.
            .flowOn(Dispatchers.Default)
            .mapLocalErrors()

    override suspend fun getSearch(deckId: Long): AppResult<SavedComboSearch?> = localCall {
        withContext(Dispatchers.Default) { dao.getSearch(deckId)?.toModel() }
    }

    override fun observeMatch(deckId: Long, comboId: String): Flow<ComboMatch?> =
        dao.observeMatch(deckId, comboId)
            .map { it?.toModelOrNull() }
            .mapLocalErrors()

    override suspend fun saveSearch(deckId: Long, search: SavedComboSearch): AppResult<Unit> = localCall {
        val rows = withContext(Dispatchers.Default) {
            search.matches.mapIndexed { index, match ->
                ComboMatchEntity(
                    deckId = deckId,
                    comboId = match.combo.id,
                    position = index,
                    category = match.category,
                    payload = json.encodeToString(Payload.serializer(), Payload(match.combo, match.missing)),
                )
            }
        }
        db.withTransaction {
            // The deck may have been deleted while the search was running.
            db.deckDao().getDeck(deckId) ?: throw AppException(AppError.NotFound)
            dao.deleteSearch(deckId)
            dao.insertSearch(
                ComboSearchEntity(
                    deckId = deckId,
                    provider = search.providerName,
                    formatVersion = FORMAT_VERSION,
                    deckFingerprint = search.deckFingerprint,
                    fetchedAt = search.fetchedAt,
                    isComplete = search.isComplete,
                    totalAvailable = search.totalAvailable,
                ),
            )
            dao.insertMatches(rows)
        }
    }

    /** A cache written in another format counts as absent: it will be searched again. */
    private fun ComboSearchWithMatches.toModel(): SavedComboSearch? {
        if (search.formatVersion != FORMAT_VERSION) return null
        val decoded = matches.sortedBy { it.position }.map { it.toModelOrNull() ?: return null }
        return SavedComboSearch(
            providerName = search.provider,
            deckFingerprint = search.deckFingerprint,
            fetchedAt = search.fetchedAt,
            matches = decoded,
            isComplete = search.isComplete,
            totalAvailable = search.totalAvailable,
        )
    }

    private fun ComboMatchEntity.toModelOrNull(): ComboMatch? = try {
        val payload = json.decodeFromString(Payload.serializer(), payload)
        ComboMatch(category, payload.combo, payload.missing)
    } catch (e: SerializationException) {
        null
    }

    companion object {
        /** Bump when the cached combo model changes incompatibly. */
        const val FORMAT_VERSION = 1
    }
}
