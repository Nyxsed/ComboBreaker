package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion

/** AI information of matchups. The matchups themselves belong to `MatchupRepository`. */
interface AiMatchupRepository {
    /** The active generation of each matchup of a deck, by matchup id; failures are `AppException`. */
    fun observeDeckInfo(deckId: Long): Flow<Map<Long, MatchupAiInfo>>

    /** Every saved generation of one matchup, newest first. */
    fun observeVersions(matchupId: Long): Flow<List<MatchupAiVersion>>

    /**
     * Saves a matchup with a new active AI generation in one transaction: [saveMatchup] stores
     * the matchup and returns its id, [info] and the stored plan become the new generation.
     * Earlier generations of the matchup stay as history. Neither change happens if either fails.
     *
     * @param replaceMatchupId the matchup to update, or `null` when a new one is created.
     */
    suspend fun saveWithInfo(
        info: MatchupAiInfo,
        replaceMatchupId: Long? = null,
        saveMatchup: suspend () -> AppResult<Long>,
    ): AppResult<Long>

    /**
     * Makes an older generation current again: its plan is saved as the matchup plan through
     * [updateMatchup], and it becomes the active generation. Comments and games are untouched.
     */
    suspend fun activateVersion(
        versionId: Long,
        updateMatchup: suspend (MatchupContent) -> AppResult<Unit>,
    ): AppResult<Unit>
}
