package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.FormatMetagame
import java.time.Instant

class FakeMetagameRepository(vararg texts: Pair<DeckFormat, String>) : MetagameRepository {
    val metagames = MutableStateFlow(texts.map { FormatMetagame(it.first, it.second, Instant.EPOCH) })

    /** Makes saving fail with this error. */
    var saveError: AppError? = null

    override fun observeMetagames(): Flow<List<FormatMetagame>> = metagames

    override suspend fun saveMetagame(format: DeckFormat, text: String): AppResult<Unit> {
        saveError?.let { return AppResult.Failure(it) }
        val others = metagames.value.filterNot { it.format == format }
        val stored = text.trim()
        metagames.update {
            if (stored.isEmpty()) others else others + FormatMetagame(format, stored, Instant.EPOCH)
        }
        return AppResult.Success(Unit)
    }
}
