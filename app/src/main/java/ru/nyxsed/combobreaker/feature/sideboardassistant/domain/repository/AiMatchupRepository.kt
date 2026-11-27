package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo

/** AI information of matchups. The matchups themselves belong to `MatchupRepository`. */
interface AiMatchupRepository {
    /** By matchup id; failures are delivered as `AppException`. */
    fun observeDeckInfo(deckId: Long): Flow<Map<Long, MatchupAiInfo>>

    /**
     * Saves a matchup with its AI information in one transaction: [saveMatchup] stores the
     * matchup and returns its id, [info] is attached to it. Neither happens if either fails.
     */
    suspend fun saveWithInfo(info: MatchupAiInfo, saveMatchup: suspend () -> AppResult<Long>): AppResult<Long>
}
