package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.FormatMetagame

/** Local metagames of formats, at most one per format. A stored text is trimmed and never blank. */
interface MetagameRepository {
    /** Failures are delivered as [ru.nyxsed.combobreaker.core.domain.error.AppException]. */
    fun observeMetagames(): Flow<List<FormatMetagame>>

    /** Replaces the metagame of [format]; a blank [text] removes it. */
    suspend fun saveMetagame(format: DeckFormat, text: String): AppResult<Unit>
}
