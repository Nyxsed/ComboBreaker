package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model

import kotlinx.serialization.Serializable

/*
 * An exchange with an AI, by the API or by hand. Serializable: the screens keep it across restarts.
 */

/** An answer of an AI, as received. */
@Serializable
data class StoredResponse(
    val text: String,
    val interaction: AIInteractionMode,
    val provider: AIProviderType? = null,
    val model: String? = null,
    val generatedAtMillis: Long,
    /** Pages the API provider reports its search used. */
    val citations: List<ResearchSource> = emptyList(),
    val searchPerformed: Boolean = false,
    /** What the API request cost; kept only for this visit. */
    val cost: RequestCost? = null,
)

@Serializable
data class CandidateChoice(
    val id: Int,
    val candidate: MatchupCandidate,
    val isSelected: Boolean = false,
)

@Serializable
data class DiscoverySummary(
    val assumptions: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val sources: List<ResearchSource> = emptyList(),
    val sourceOrigin: SourceOrigin = SourceOrigin.NONE,
    /** How and when the list was obtained: it ages with the metagame. */
    val interaction: AIInteractionMode = AIInteractionMode.MANUAL,
    val receivedAtMillis: Long = 0,
    val knowledgeMode: KnowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    /** The API service reports that it searched the web. */
    val isSearchReported: Boolean = false,
    val cost: RequestCost? = null,
)
