package ru.nyxsed.combobreaker.feature.deckcoach.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SavedDeckCoachReport

interface DeckCoachRepository {
    /** All saved analyses of the deck, newest first. Older ones are never overwritten. */
    fun observeReports(deckId: Long): Flow<List<SavedDeckCoachReport>>

    suspend fun save(report: DeckCoachReport): AppResult<Long>

    /** Removes one saved analysis; the others stay. */
    suspend fun delete(id: Long): AppResult<Unit>
}
