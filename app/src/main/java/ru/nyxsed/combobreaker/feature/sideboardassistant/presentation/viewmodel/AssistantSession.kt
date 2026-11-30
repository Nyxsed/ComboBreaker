package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupCandidate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestCost
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin

/*
 * The work of one visit of the assistant. Serialized into the saved state: in the manual mode the
 * user leaves the app to ask another AI, and the system may stop the app meanwhile. Answers are
 * kept as received and read again, so no result is ever stored in a second format.
 */

enum class AssistantStep {
    MODE,
    FORM,

    /** Discovery in the manual mode: prompt out, answer in. */
    DISCOVERY_EXCHANGE,
    CANDIDATES,

    /** The plans of the chosen candidates. */
    BATCH,

    /** One plan in the manual mode: prompt out, answer in. */
    PLAN_EXCHANGE,
    PREVIEW,
}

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

/** One opponent to make a plan for. */
@Serializable
data class PlanItem(
    val id: Int,
    val parameters: RequestParameters,
    val response: StoredResponse? = null,
    /** The opponent was chosen from the proposals of a discovery. */
    val isFromDiscovery: Boolean = false,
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

@Serializable
data class AssistantSession(
    val step: AssistantStep = AssistantStep.MODE,
    /** What the form shows. */
    val form: RequestParameters = RequestParameters(),
    val interaction: AIInteractionMode = AIInteractionMode.MANUAL,
    /** The parameters the discovery was asked with. */
    val discoveryParameters: RequestParameters? = null,
    val discoverySummary: DiscoverySummary? = null,
    val candidates: List<CandidateChoice> = emptyList(),
    val plans: List<PlanItem> = emptyList(),
    val openPlanId: Int? = null,
    val nextId: Int = 1,
) {
    val openPlan: PlanItem? get() = plans.firstOrNull { it.id == openPlanId }

    fun withPlan(id: Int, change: (PlanItem) -> PlanItem): AssistantSession =
        copy(plans = plans.map { if (it.id == id) change(it) else it })
}
