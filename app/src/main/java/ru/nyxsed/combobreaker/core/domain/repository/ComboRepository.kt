package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.SavedComboSearch

/**
 * Local cache of combo searches, one per deck. Failures of flows are delivered as
 * [ru.nyxsed.combobreaker.core.domain.error.AppException].
 */
interface ComboRepository {
    /** Emits `null` while the deck has no saved search. */
    fun observeSearch(deckId: Long): Flow<SavedComboSearch?>

    suspend fun getSearch(deckId: Long): AppResult<SavedComboSearch?>

    /** One combo of the deck's saved search; emits `null` if it is not there. */
    fun observeMatch(deckId: Long, comboId: String): Flow<ComboMatch?>

    /** Replaces the saved search of the deck. */
    suspend fun saveSearch(deckId: Long, search: SavedComboSearch): AppResult<Unit>
}
