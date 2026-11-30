package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase

import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DiscoveryResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PlanVariant
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection

/**
 * Models sometimes write the references of a request, such as `MB_001`, into their texts. Here they
 * become card names again. Only texts are changed: the fields that point to cards keep references.
 *
 * Use it only for an answer made for the same request: in another version of the deck the same
 * reference may mean another card. A reference the request does not have stays as it is.
 */
class CardRefNames(request: SideboardRecommendationRequest) {

    private val names: Map<String, String> =
        request.snapshot.cards.associate { it.ref to it.name } +
            request.opponentCards.associate { it.ref to it.name }

    fun apply(text: String): String {
        if (!REF.containsMatchIn(text)) return text
        // "Lava Spike (MB_001)" and "MB_001 (Lava Spike)" must not repeat the name.
        val withoutRepeats = names.entries.fold(text) { result, (ref, name) ->
            if (ref !in result) {
                result
            } else {
                result.replace("$name ($ref)", name).replace("$ref ($name)", name)
            }
        }
        return REF.replace(withoutRepeats) { names[it.value] ?: it.value }
    }

    fun apply(texts: List<String>): List<String> = texts.map(::apply)

    fun apply(draft: SideboardRecommendationDraft): SideboardRecommendationDraft = draft.copy(
        matchupName = apply(draft.matchupName),
        onThePlay = apply(draft.onThePlay),
        onTheDraw = apply(draft.onTheDraw),
        notes = apply(draft.notes),
        assumptions = apply(draft.assumptions),
        warnings = apply(draft.warnings),
    )

    fun apply(result: DiscoveryResult): DiscoveryResult = result.copy(
        candidates = result.candidates.map {
            it.copy(
                name = apply(it.name),
                description = apply(it.description),
                whyPrepare = apply(it.whyPrepare),
                deckReason = apply(it.deckReason),
                basis = apply(it.basis),
            )
        },
        assumptions = apply(result.assumptions),
        warnings = apply(result.warnings),
    )

    private fun apply(variant: PlanVariant) = PlanVariant(
        cardsIn = variant.cardsIn.map { it.copy(reason = apply(it.reason)) },
        cardsOut = variant.cardsOut.map { it.copy(reason = apply(it.reason)) },
        gamePlan = apply(variant.gamePlan),
    )

    private companion object {
        val PREFIXES = (SnapshotSection.entries.map { it.refPrefix } + "OPP").joinToString("|")
        val REF = Regex("(?<![A-Za-z0-9])(?:$PREFIXES)_[0-9]{3,}(?![A-Za-z0-9])")
    }
}
