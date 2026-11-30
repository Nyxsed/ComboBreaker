package ru.nyxsed.combobreaker.core.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.FormatMetagameEntity
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.FormatMetagame
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** [MetagameRepository] working only with the local Room database. */
class OfflineMetagameRepository @Inject constructor(
    db: ComboBreakerDatabase,
    private val clock: Clock,
) : MetagameRepository {

    private val dao = db.metagameDao()

    override fun observeMetagames(): Flow<List<FormatMetagame>> =
        dao.observeAll()
            .map { rows -> rows.map { FormatMetagame(it.format, it.text, Instant.ofEpochMilli(it.updatedAt)) } }
            .mapLocalErrors()

    override suspend fun saveMetagame(format: DeckFormat, text: String): AppResult<Unit> = localCall {
        val stored = text.trim()
        if (stored.isEmpty()) {
            dao.delete(format)
        } else {
            dao.upsert(FormatMetagameEntity(format, stored, clock.millis()))
        }
    }
}
