package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository

class FakeAiMatchupRepository : AiMatchupRepository {
    val info = MutableStateFlow<Map<Long, MatchupAiInfo>>(emptyMap())

    override fun observeDeckInfo(deckId: Long): Flow<Map<Long, MatchupAiInfo>> = info.map { it }

    override suspend fun saveWithInfo(
        info: MatchupAiInfo,
        saveMatchup: suspend () -> AppResult<Long>,
    ): AppResult<Long> {
        val result = saveMatchup()
        if (result is AppResult.Success) this.info.update { it + (result.data to info.copy(matchupId = result.data)) }
        return result
    }
}
