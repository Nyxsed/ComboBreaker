package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.core.model.PlayOrder

/*
 * What comes back. Serializable because it is kept with a saved matchup and across restarts.
 */

/** A source of web research. */
@Serializable
data class ResearchSource(
    val title: String,
    val url: String,
    /** As the source states it; the app does not guess dates. */
    val publishedAt: String? = null,
    val accessedAt: String? = null,
    val description: String? = null,
)

/** Where the sources of a result come from, which tells how much they can be trusted. */
enum class SourceOrigin {
    /** There are none. */
    NONE,

    /** Reported by the API provider as the pages its search actually used. */
    PROVIDER_SEARCH,

    /** Written into the answer of an external AI; the app cannot check them. */
    STATED_BY_AI,
}

/** How useful preparing is, judged from the available information. Not a share of the metagame. */
enum class CandidatePriority { HIGH, MEDIUM, LOW }

/** An opponent worth preparing for, proposed by discovery or added by the user. */
@Serializable
data class MatchupCandidate(
    val name: String,
    val description: String = "",
    val whyPrepare: String = "",
    /** What in our deck makes this matchup important. */
    val deckReason: String = "",
    val priority: CandidatePriority = CandidatePriority.MEDIUM,
    /** What the recommendation rests on. */
    val basis: String = "",
    val sources: List<ResearchSource> = emptyList(),
    val isAddedByUser: Boolean = false,
)

@Serializable
data class RecommendedChange(
    val cardRef: String,
    val quantity: Int,
    val reason: String,
)

/** How a result was produced. Never contains keys or other secrets. */
@Serializable
data class GenerationInfo(
    val interaction: AIInteractionMode,
    /** `null` in the manual mode: the app does not know which AI was used. */
    val provider: AIProviderType? = null,
    val model: String? = null,
    val generatedAtMillis: Long,
    val promptVersion: Int,
    val deckFingerprint: String,
    val mode: SideboardAssistantMode,
    val knowledgeMode: KnowledgeMode,
    /** The provider reported that a web search was made. Never true in the manual mode. */
    val usedWebResearch: Boolean = false,
)

/** The changes and the game plan for one play order. */
data class PlanVariant(
    val cardsIn: List<RecommendedChange>,
    val cardsOut: List<RecommendedChange>,
    val gamePlan: String,
)

/**
 * A parsed plan, not yet saved: one for each play order. [matchupName] and [format] are as the
 * answer states them.
 */
data class SideboardRecommendationDraft(
    val schemaVersion: Int,
    val deckFingerprint: String,
    val matchupName: String,
    val format: String,
    val onThePlay: PlanVariant,
    val onTheDraw: PlanVariant,
    val notes: String = "",
    val assumptions: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val sources: List<ResearchSource> = emptyList(),
    val sourceOrigin: SourceOrigin = SourceOrigin.NONE,
    val generation: GenerationInfo? = null,
) {
    fun variant(order: PlayOrder): PlanVariant = when (order) {
        PlayOrder.ON_THE_PLAY -> onThePlay
        PlayOrder.ON_THE_DRAW -> onTheDraw
    }
}

/** The parsed answer of a discovery request. */
data class DiscoveryResult(
    val schemaVersion: Int,
    val deckFingerprint: String,
    val format: String,
    val candidates: List<MatchupCandidate>,
    val assumptions: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val sourceOrigin: SourceOrigin = SourceOrigin.NONE,
    /** Sources of the whole search that the provider did not attribute to one candidate. */
    val sources: List<ResearchSource> = emptyList(),
)

/** Why a matchup is still waiting for its plan. Stored by name: never rename them. */
enum class PendingPlan {
    /** The opponent was chosen or proposed, but its plan was not asked for. */
    NOT_REQUESTED,
    API_ERROR,
    UNREADABLE,

    /** The answer did not pass the checks against the deck. */
    INVALID,
}

/** The AI information kept with a saved matchup. */
@Serializable
data class MatchupAiInfo(
    val matchupId: Long,
    val generation: GenerationInfo,
    /** Explanations of the changes as recommended; the plan may be edited later. */
    val explanations: List<ChangeExplanation>,
    val assumptions: List<String>,
    val warnings: List<String>,
    val sources: List<ResearchSource>,
    val sourceOrigin: SourceOrigin,
    val opponentDescription: String = "",
    /** Saved beside an earlier matchup of the same opponent instead of replacing it. */
    val isCopy: Boolean = false,
    /** Set for a matchup made without a plan; it means nothing once the matchup is filled. */
    val pending: PendingPlan? = null,
)

@Serializable
data class ChangeExplanation(
    val cardId: Long,
    val cardName: String,
    val isIn: Boolean,
    val quantity: Int,
    val reason: String,
    /** Saved before plans had a play order: those served both, the first is the one on the play. */
    val playOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
)
