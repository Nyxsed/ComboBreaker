package ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.MatchupAiInfoEntity
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ChangeExplanation
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PendingPlan
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import javax.inject.Inject

class OfflineAiMatchupRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
) : AiMatchupRepository {

    private val dao = db.matchupAiInfoDao()
    private val json = Json { ignoreUnknownKeys = true }

    override fun observeDeckInfo(deckId: Long): Flow<Map<Long, MatchupAiInfo>> =
        dao.observeDeckInfo(deckId)
            .map { rows -> rows.mapNotNull { it.toModel() }.associateBy { it.matchupId } }
            .mapLocalErrors()

    override suspend fun saveWithInfo(
        info: MatchupAiInfo,
        saveMatchup: suspend () -> AppResult<Long>,
    ): AppResult<Long> = localCall {
        db.withTransaction {
            when (val saved = saveMatchup()) {
                is AppResult.Failure -> throw AppException(saved.error)
                is AppResult.Success -> saved.data.also { dao.upsert(info.toEntity(it)) }
            }
        }
    }

    private fun MatchupAiInfo.toEntity(matchupId: Long) = MatchupAiInfoEntity(
        matchupId = matchupId,
        deckFingerprint = generation.deckFingerprint,
        generatedAt = generation.generatedAtMillis,
        payload = json.encodeToString(
            Payload.serializer(),
            Payload(
                generation, explanations, assumptions, warnings, sources, sourceOrigin, opponentDescription,
                isCopy, pending,
            ),
        ),
    )

    /** Information that cannot be read is left out; the matchup itself is not affected. */
    private fun MatchupAiInfoEntity.toModel(): MatchupAiInfo? = try {
        val stored = json.decodeFromString(Payload.serializer(), payload)
        MatchupAiInfo(
            matchupId = matchupId,
            generation = stored.generation,
            explanations = stored.explanations,
            assumptions = stored.assumptions,
            warnings = stored.warnings,
            sources = stored.sources,
            sourceOrigin = stored.sourceOrigin,
            opponentDescription = stored.opponentDescription,
            isCopy = stored.isCopy,
            pending = stored.pending,
        )
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Stored format: only add fields with defaults. */
    @Serializable
    private data class Payload(
        val generation: GenerationInfo,
        val explanations: List<ChangeExplanation>,
        val assumptions: List<String> = emptyList(),
        val warnings: List<String> = emptyList(),
        val sources: List<ResearchSource> = emptyList(),
        val sourceOrigin: SourceOrigin = SourceOrigin.NONE,
        val opponentDescription: String = "",
        val isCopy: Boolean = false,
        val pending: PendingPlan? = null,
    )
}
