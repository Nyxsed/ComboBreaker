package ru.nyxsed.combobreaker.core.domain.integration

import ru.nyxsed.combobreaker.core.domain.error.AppResult

/**
 * Contract of a combo lookup service (e.g. Commander Spellbook).
 *
 * The result model is intentionally minimal; it will be refined together with the first real
 * integration, based on that service's documented API. No implementations exist yet.
 */
interface ComboProvider {
    /** Human-readable provider name, used to attribute results. */
    val providerName: String

    suspend fun findCombos(cardNames: List<String>): AppResult<List<Combo>>
}

data class Combo(
    /** Identifier of the combo in the provider. */
    val id: String,
    val cardNames: List<String>,
    /** What the combo achieves, as described by the provider. */
    val description: String,
    val url: String? = null,
)
