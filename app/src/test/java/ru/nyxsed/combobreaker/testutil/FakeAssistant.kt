package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository

class FakeAiMatchupRepository : AiMatchupRepository {
    val info = MutableStateFlow<Map<Long, MatchupAiInfo>>(emptyMap())
    val versions = MutableStateFlow<Map<Long, List<MatchupAiVersion>>>(emptyMap())
    private var nextVersionId = 1L

    override fun observeDeckInfo(deckId: Long): Flow<Map<Long, MatchupAiInfo>> = info.map { it }

    override fun observeVersions(matchupId: Long): Flow<List<MatchupAiVersion>> =
        versions.map { it[matchupId].orEmpty() }

    override suspend fun saveWithInfo(
        info: MatchupAiInfo,
        replaceMatchupId: Long?,
        saveMatchup: suspend () -> AppResult<Long>,
    ): AppResult<Long> {
        val result = saveMatchup()
        if (result is AppResult.Success) {
            val saved = info.copy(matchupId = result.data)
            this.info.update { it + (result.data to saved) }
            val version = MatchupAiVersion(
                id = nextVersionId++,
                matchupId = result.data,
                isActive = true,
                info = saved,
            )
            versions.update { all ->
                val previous = all[result.data].orEmpty().map { it.copy(isActive = false) }
                all + (result.data to (listOf(version) + previous))
            }
        }
        return result
    }

    override suspend fun activateVersion(
        versionId: Long,
        updateMatchup: suspend (MatchupContent) -> AppResult<Unit>,
    ): AppResult<Unit> = AppResult.Failure(AppError.NotFound)
}
