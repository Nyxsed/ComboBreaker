package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel

/** How strictly the shape of an answer is asked for. */
enum class OutputPreference {
    /** The strictest the model is known or may be able to do. */
    AUTO,

    /** Only ask for JSON, without the schema. */
    JSON_ONLY,

    /** Ask for nothing: the prompt alone describes the answer. */
    PROMPT_ONLY,
}

/** Settings of the API mode. Keys are not settings: they are in the encrypted key store. */
@Serializable
data class AIProviderSettings(
    /** `false` forbids every request to an AI service. */
    val isApiAllowed: Boolean = false,
    /** `null` is the manual mode. */
    val provider: AIProviderType? = null,
    /** The chosen model of each provider. */
    val models: Map<AIProviderType, LLMModel> = emptyMap(),
    /** Whether API requests may use the web search, which may cost extra. */
    val isWebSearchAllowed: Boolean = false,
    val outputPreference: OutputPreference = OutputPreference.AUTO,
    val maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
    /** `null` keeps the model's default. */
    val temperature: Double? = null,
    /** The currency costs are shown in. */
    val costCurrency: CostCurrency = CostCurrency.USD,
    /** The price of a dollar in roubles, typed by the user. */
    val rubPerUsd: Double? = null,
) {
    val model: LLMModel?
        get() {
            val chosen = provider?.let { models[it] } ?: return null
            if (provider != AIProviderType.DEEPSEEK) return chosen
            // A stored model may be older than what the app knows about the search.
            return chosen.copy(webSearch = DeepSeekWebSearch.support(chosen.id))
        }

    companion object {
        // Reasoning of "thinking" models counts too, so the limit is generous.
        const val DEFAULT_MAX_OUTPUT_TOKENS = 16_384
        const val MIN_OUTPUT_TOKENS = 1_024
        const val MAX_OUTPUT_TOKENS = 65_536
    }
}
