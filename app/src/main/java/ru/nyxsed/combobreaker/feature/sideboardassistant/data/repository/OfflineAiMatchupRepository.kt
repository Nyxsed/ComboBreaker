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
import ru.nyxsed.combobreaker.core.database.entity.MatchupAiGenerationEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupWithChanges
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ChangeExplanation
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupPlanEntrySnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupPlanSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PendingPlan
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import javax.inject.Inject

class OfflineAiMatchupRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
) : AiMatchupRepository {

    private val dao = db.matchupAiGenerationDao()
    private val json = Json { ignoreUnknownKeys = true }

    override fun observeDeckInfo(deckId: Long): Flow<Map<Long, MatchupAiInfo>> =
        dao.observeDeckActive(deckId)
            .map { rows -> rows.mapNotNull { it.toModel() }.associateBy { it.matchupId } }
            .mapLocalErrors()

    override fun observeVersions(matchupId: Long): Flow<List<MatchupAiVersion>> =
        dao.observeMatchupGenerations(matchupId)
            .map { rows -> rows.mapNotNull { it.toVersion() } }
            .mapLocalErrors()

    override suspend fun saveWithInfo(
        info: MatchupAiInfo,
        replaceMatchupId: Long?,
        saveMatchup: suspend () -> AppResult<Long>,
    ): AppResult<Long> = localCall {
        db.withTransaction {
            if (replaceMatchupId != null) prepareBeforeReplacement(replaceMatchupId)
            val savedId = when (val saved = saveMatchup()) {
                is AppResult.Failure -> throw AppException(saved.error)
                is AppResult.Success -> saved.data
            }
            val payload = Payload(
                generation = info.generation,
                explanations = info.explanations,
                assumptions = info.assumptions,
                warnings = info.warnings,
                sources = info.sources,
                sourceOrigin = info.sourceOrigin,
                opponentDescription = info.opponentDescription,
                isCopy = info.isCopy,
                pending = info.pending,
                plan = snapshotOf(savedId),
            )
            dao.deactivateAll(savedId)
            dao.insert(
                MatchupAiGenerationEntity(
                    matchupId = savedId,
                    deckFingerprint = info.generation.deckFingerprint,
                    generatedAt = info.generation.generatedAtMillis,
                    isActive = true,
                    payload = encode(payload),
                ),
            )
            savedId
        }
    }

    override suspend fun activateVersion(
        versionId: Long,
        updateMatchup: suspend (MatchupContent) -> AppResult<Unit>,
    ): AppResult<Unit> = localCall {
        db.withTransaction {
            val entity = dao.get(versionId) ?: throw AppException(AppError.NotFound)
            val stored = decode(entity.payload) ?: throw AppException(AppError.NotFound)
            val plan = stored.plan ?: throw AppException(AppError.NotFound)
            if (stored.generation == null) throw AppException(AppError.InvalidSideboardPlan)
            val current = db.matchupDao().getWithChanges(entity.matchupId)
                ?: throw AppException(AppError.NotFound)
            val content = MatchupContent(
                deckId = current.matchup.deckId,
                opponentName = current.matchup.opponentName,
                format = current.matchup.format,
                notes = plan.notes.ifBlank { null },
                notesOnTheDraw = plan.notesOnTheDraw.ifBlank { null },
                entries = plan.entries.map {
                    SideboardEntry(it.cardId, it.action, it.quantity, it.playOrder)
                },
            )
            when (val updated = updateMatchup(content)) {
                is AppResult.Failure -> throw AppException(updated.error)
                is AppResult.Success -> Unit
            }
            dao.deactivateAll(entity.matchupId)
            dao.activate(versionId)
        }
    }

    /**
     * Before a new generation replaces a matchup, remember the plan of an old row stored before
     * plan snapshots existed; a pending row is not a generation and is dropped. A filled matchup
     * that had no AI generation keeps its manual plan as the oldest version.
     */
    private suspend fun prepareBeforeReplacement(matchupId: Long) {
        val generations = dao.generations(matchupId)
        val active = generations.firstOrNull { it.isActive }
        if (active != null) {
            val stored = decode(active.payload) ?: return
            when {
                stored.pending != null -> dao.delete(active.id)
                stored.generation != null && stored.plan == null -> {
                    val plan = snapshotOf(matchupId) ?: return
                    dao.update(active.copy(payload = encode(stored.copy(plan = plan))))
                }
            }
            return
        }
        if (generations.isNotEmpty()) return
        val row = db.matchupDao().getWithChanges(matchupId) ?: return
        val plan = row.toSnapshot()
        if (plan.entries.isEmpty() && plan.notes.isBlank() && plan.notesOnTheDraw.isBlank()) return
        dao.insert(
            MatchupAiGenerationEntity(
                matchupId = matchupId,
                deckFingerprint = "",
                generatedAt = row.matchup.updatedAt.toEpochMilli(),
                isActive = false,
                payload = encode(Payload(plan = plan)),
            ),
        )
    }

    private fun encode(payload: Payload): String = json.encodeToString(Payload.serializer(), payload)

    private suspend fun snapshotOf(matchupId: Long): MatchupPlanSnapshot? {
        val row = db.matchupDao().getWithChanges(matchupId) ?: return null
        return row.toSnapshot()
    }

    private fun MatchupWithChanges.toSnapshot() = MatchupPlanSnapshot(
        entries = changes.map {
            MatchupPlanEntrySnapshot(
                cardId = it.change.cardId,
                cardName = it.card.name,
                action = it.change.action,
                quantity = it.change.quantity,
                playOrder = it.change.playOrder,
            )
        },
        notes = matchup.notes.orEmpty(),
        notesOnTheDraw = matchup.notesOnTheDraw.orEmpty(),
    )

    private fun MatchupAiGenerationEntity.toModel(): MatchupAiInfo? {
        val stored = decode(payload) ?: return null
        val generation = stored.generation ?: return null
        return MatchupAiInfo(
            matchupId = matchupId,
            generation = generation,
            explanations = stored.explanations,
            assumptions = stored.assumptions,
            warnings = stored.warnings,
            sources = stored.sources,
            sourceOrigin = stored.sourceOrigin,
            opponentDescription = stored.opponentDescription,
            isCopy = stored.isCopy,
            pending = stored.pending,
        )
    }

    private fun MatchupAiGenerationEntity.toVersion(): MatchupAiVersion? {
        val stored = decode(payload) ?: return null
        val info = stored.generation?.let { generation ->
            MatchupAiInfo(
                matchupId = matchupId,
                generation = generation,
                explanations = stored.explanations,
                assumptions = stored.assumptions,
                warnings = stored.warnings,
                sources = stored.sources,
                sourceOrigin = stored.sourceOrigin,
                opponentDescription = stored.opponentDescription,
                isCopy = stored.isCopy,
                pending = stored.pending,
            )
        }
        return MatchupAiVersion(
            id = id,
            matchupId = matchupId,
            isActive = isActive,
            info = info,
            plan = stored.plan,
        )
    }

    private fun decode(payload: String): Payload? = try {
        json.decodeFromString(Payload.serializer(), payload)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Stored format: only add fields with defaults. */
    @Serializable
    private data class Payload(
        /** `null` for the manual plan kept before the first AI generation. */
        val generation: GenerationInfo? = null,
        val explanations: List<ChangeExplanation> = emptyList(),
        val assumptions: List<String> = emptyList(),
        val warnings: List<String> = emptyList(),
        val sources: List<ResearchSource> = emptyList(),
        val sourceOrigin: SourceOrigin = SourceOrigin.NONE,
        val opponentDescription: String = "",
        val isCopy: Boolean = false,
        val pending: PendingPlan? = null,
        /** The plan the generation produced; absent in rows written before plan snapshots. */
        val plan: MatchupPlanSnapshot? = null,
    )
}
