package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidateChoice
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DiscoverySummary
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.StoredResponse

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

/** One opponent to make a plan for. */
@Serializable
data class PlanItem(
    val id: Int,
    val parameters: RequestParameters,
    val response: StoredResponse? = null,
    /** The opponent was chosen from the proposals of a discovery. */
    val isFromDiscovery: Boolean = false,
    /** The API request of this plan that runs or has failed. */
    val jobId: Long? = null,
)

@Serializable
data class AssistantSession(
    val step: AssistantStep = AssistantStep.MODE,
    /** What the form shows. */
    val form: RequestParameters = RequestParameters(),
    val interaction: AIInteractionMode = AIInteractionMode.MANUAL,
    /** The parameters the discovery was asked with. */
    val discoveryParameters: RequestParameters? = null,
    /** The API request of the discovery that runs or has failed. */
    val discoveryJobId: Long? = null,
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
