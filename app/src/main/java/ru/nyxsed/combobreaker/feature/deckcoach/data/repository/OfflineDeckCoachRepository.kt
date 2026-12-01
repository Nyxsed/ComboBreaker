package ru.nyxsed.combobreaker.feature.deckcoach.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.DeckCoachReportEntity
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SavedDeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.DeckCoachRepository
import javax.inject.Inject

class OfflineDeckCoachRepository @Inject constructor(
    db: ComboBreakerDatabase,
) : DeckCoachRepository {

    private val dao = db.deckCoachDao()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override fun observeReports(deckId: Long): Flow<List<SavedDeckCoachReport>> =
        dao.observeReports(deckId)
            // A report that cannot be read is skipped; the others stay available.
            .map { rows -> rows.mapNotNull { row -> decode(row.payload)?.let { SavedDeckCoachReport(row.id, it) } } }
            .mapLocalErrors()

    override suspend fun save(report: DeckCoachReport): AppResult<Long> = localCall {
        dao.insert(
            DeckCoachReportEntity(
                deckId = report.deckId,
                deckFingerprint = report.deckFingerprint,
                createdAt = report.generation.createdAtMillis,
                payload = json.encodeToString(DeckCoachReport.serializer(), report),
            ),
        )
    }

    override suspend fun delete(id: Long): AppResult<Unit> = localCall { dao.delete(id) }

    private fun decode(payload: String): DeckCoachReport? = try {
        json.decodeFromString(DeckCoachReport.serializer(), payload)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
