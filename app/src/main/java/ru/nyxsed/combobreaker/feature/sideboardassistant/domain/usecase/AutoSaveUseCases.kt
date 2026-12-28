package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PendingPlan
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves what comes from the AI without asking the user. Nothing the user has is overwritten: only
 * an empty matchup is filled in place; beside any other a copy is made and marked as one.
 */
@Singleton
class AutoSaveAiMatchupUseCase @Inject constructor(
    private val matchupRepository: MatchupRepository,
    private val observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    private val saveAiMatchup: SaveAiMatchupUseCase,
    private val saveMatchup: SaveMatchupUseCase,
    private val aiMatchups: AiMatchupRepository,
    private val clock: Clock,
) {
    /** One at a time: each save decides by the matchups the earlier ones left. */
    private val mutex = Mutex()

    suspend fun save(
        deckId: Long,
        draft: SideboardRecommendationDraft,
        parameters: RequestParameters,
        generation: GenerationInfo,
    ): SaveDraftResult = mutex.withLock {
        val matchups = try {
            matchupRepository.observeDeckMatchups(deckId).first()
        } catch (e: AppException) {
            return SaveDraftResult.Failed(e.error)
        }
        val revision = parameters.revision
        // A new plan of a matchup concerns that one; otherwise all of the same opponent.
        val rivals = if (revision != null) {
            matchups.filter { it.matchup.id == revision.matchupId }
        } else {
            matchups.filter { it.isAgainst(draft.matchupName) }
        }
        // A new plan belongs to the matchup of the same opponent: the previous plan stays as an
        // older generation instead of a duplicate matchup being created beside it.
        val target = rivals.firstOrNull { it.isEmpty } ?: rivals.maxByOrNull { it.matchup.updatedAt }
        saveAiMatchup(
            deckId, draft, parameters, generation,
            replaceMatchupId = target?.matchup?.id,
            isCopy = false,
        )
    }

    /**
     * A matchup without a plan, to be generated later.
     *
     * @return `false` if the deck already has a matchup against this opponent, so none was made.
     */
    suspend fun createEmpty(
        deckId: Long,
        parameters: RequestParameters,
        reason: PendingPlan,
    ): Boolean = mutex.withLock {
        val name = parameters.opponentName.trim()
        try {
            if (name.isEmpty()) return false
            if (matchupRepository.observeDeckMatchups(deckId).first().any { it.isAgainst(name) }) return false
            val snapshot = observeDeckSnapshot(deckId).first()
            val info = MatchupAiInfo(
                matchupId = 0,
                generation = GenerationInfo(
                    interaction = AIInteractionMode.API,
                    generatedAtMillis = clock.millis(),
                    promptVersion = PromptBuilder.VERSION,
                    deckFingerprint = snapshot.fingerprint,
                    mode = parameters.mode,
                    knowledgeMode = parameters.knowledgeMode,
                ),
                explanations = emptyList(),
                assumptions = emptyList(),
                warnings = emptyList(),
                sources = emptyList(),
                sourceOrigin = SourceOrigin.NONE,
                // A later request for this matchup knows what was known about the opponent.
                opponentDescription = parameters.opponentDescription,
                pending = reason,
            )
            val content = MatchupContent(deckId, name, snapshot.format, notes = null, entries = emptyList())
            aiMatchups.saveWithInfo(info) { saveMatchup(null, content) } is AppResult.Success
        } catch (_: AppException) {
            false
        }
    }

    private fun MatchupPlan.isAgainst(name: String) =
        ArchetypeNames.key(matchup.opponentName) == ArchetypeNames.key(name)
}

/** A matchup with nothing to lose: no changes and no advice. */
val MatchupPlan.isEmpty: Boolean
    get() = changes.isEmpty() && matchup.notes.isNullOrBlank() && matchup.notesOnTheDraw.isNullOrBlank()
