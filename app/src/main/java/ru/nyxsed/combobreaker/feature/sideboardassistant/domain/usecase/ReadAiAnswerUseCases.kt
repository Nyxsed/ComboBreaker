package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase

import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanValidation
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DiscoverySummary
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupCandidate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.StoredResponse
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** An answer about a plan, read and checked against a version of the deck. */
data class PlanReading(
    val draft: SideboardRecommendationDraft,
    val validation: PlanValidation,
    /** The answer named sources although no web research was asked for; they are not shown. */
    val ignoredSources: Int,
    /** Web research was asked of the API, but the service reports no search. */
    val isSearchMissing: Boolean,
)

/** Reads the answer about a plan; the same for the screen and a request that outlived it. */
class ReadPlanAnswerUseCase @Inject constructor(
    private val parser: AiResponseParser,
    private val validator: SideboardRecommendationValidator,
    private val clock: Clock,
) {
    /** @return `null` if the text cannot be read as a plan. */
    operator fun invoke(
        response: StoredResponse,
        parameters: RequestParameters,
        isFromDiscovery: Boolean,
        snapshot: DeckSnapshot,
    ): PlanReading? {
        val parsed = (parser.parsePlan(response.text) as? ParseResult.Success)?.value ?: return null
        val isManual = response.interaction == AIInteractionMode.MANUAL
        val (sources, origin) = if (isManual) {
            SourcePolicy.manual(parsed.sources, parameters.knowledgeMode)
        } else {
            SourcePolicy.api(response.citations, clock.dateOf(response.generatedAtMillis))
        }
        val request = DeckSnapshotFactory.request(snapshot, parameters)
        // After the deck changed, the references of an older answer may mean other cards.
        val texts = if (parsed.deckFingerprint == snapshot.fingerprint) CardRefNames(request).apply(parsed) else parsed
        val draft = texts.copy(
            // A new plan keeps the name of its matchup, however the answer spells the opponent.
            matchupName = if (parameters.revision != null) parameters.opponentName else texts.matchupName,
            sources = sources,
            sourceOrigin = origin,
            generation = GenerationInfo(
                interaction = response.interaction,
                provider = response.provider,
                model = response.model,
                generatedAtMillis = response.generatedAtMillis,
                promptVersion = PromptBuilder.VERSION,
                deckFingerprint = parsed.deckFingerprint,
                mode = if (isFromDiscovery) {
                    SideboardAssistantMode.MATCHUP_DISCOVERY
                } else {
                    SideboardAssistantMode.DIRECT_MATCHUP
                },
                knowledgeMode = parameters.knowledgeMode,
                usedWebResearch = !isManual && response.searchPerformed,
            ),
        )
        return PlanReading(
            draft = draft,
            validation = validator.validate(draft, request),
            ignoredSources = if (isManual) parsed.sources.size - sources.size else 0,
            isSearchMissing = !isManual && !response.searchPerformed &&
                parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH,
        )
    }
}

sealed interface DiscoveryReading {
    data class Success(val candidates: List<MatchupCandidate>, val summary: DiscoverySummary) : DiscoveryReading

    data class Unreadable(val error: ParseError) : DiscoveryReading

    /** A discovery answer that does not belong to this request. */
    data class Rejected(val errors: List<PlanError>) : DiscoveryReading
}

class ReadDiscoveryAnswerUseCase @Inject constructor(
    private val parser: AiResponseParser,
    private val validator: SideboardRecommendationValidator,
    private val clock: Clock,
) {
    operator fun invoke(
        response: StoredResponse,
        parameters: RequestParameters,
        snapshot: DeckSnapshot,
    ): DiscoveryReading {
        val answer = when (val result = parser.parseDiscovery(response.text)) {
            is ParseResult.Failure -> return DiscoveryReading.Unreadable(result.error)
            is ParseResult.Success -> result.value
        }
        val request = DeckSnapshotFactory.request(snapshot, parameters)
        val errors = validator.validate(answer, request)
        if (errors.isNotEmpty()) return DiscoveryReading.Rejected(errors)
        val parsed = CardRefNames(request).apply(answer)
        // Per candidate sources can only be those an external AI states; an API's citations
        // belong to the whole search and are shown as such.
        val isManual = response.interaction == AIInteractionMode.MANUAL
        val candidates = parsed.candidates.map { candidate ->
            candidate.copy(
                sources = if (isManual) {
                    SourcePolicy.manual(candidate.sources, parameters.knowledgeMode).first
                } else {
                    emptyList()
                },
            )
        }
        val (sources, origin) = if (isManual) {
            SourcePolicy.manual(candidates.flatMap { it.sources }, parameters.knowledgeMode)
        } else {
            SourcePolicy.api(response.citations, clock.dateOf(response.generatedAtMillis))
        }
        return DiscoveryReading.Success(
            candidates,
            DiscoverySummary(
                assumptions = parsed.assumptions,
                warnings = parsed.warnings,
                sources = sources,
                sourceOrigin = origin,
                interaction = response.interaction,
                receivedAtMillis = response.generatedAtMillis,
                knowledgeMode = parameters.knowledgeMode,
                isSearchReported = !isManual && response.searchPerformed,
                cost = response.cost,
            ),
        )
    }
}

private fun Clock.dateOf(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toString()
