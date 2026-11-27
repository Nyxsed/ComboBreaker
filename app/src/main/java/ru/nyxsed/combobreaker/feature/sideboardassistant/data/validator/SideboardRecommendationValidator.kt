package ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator

import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DiscoveryResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchStructure
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RecommendedChange
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRules
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.contractCode
import javax.inject.Inject

/** Why a result cannot be saved. */
sealed interface PlanError {
    data class UnsupportedSchemaVersion(val version: Int) : PlanError

    /** The answer was made for another version of the deck, or for another request. */
    data class FingerprintMismatch(val expected: String, val found: String) : PlanError

    data object EmptyMatchupName : PlanError

    data class FormatMismatch(val expected: String, val found: String) : PlanError

    data object EmptyGamePlan : PlanError

    data class UnknownCard(val ref: String, val isIn: Boolean) : PlanError

    /** IN must come from the sideboard, OUT from the main deck. */
    data class WrongSection(
        val ref: String,
        val isIn: Boolean,
        val cardName: String,
        val section: SnapshotSection,
    ) : PlanError

    data class NonPositiveQuantity(val ref: String, val isIn: Boolean, val quantity: Int) : PlanError

    data class TooManyCopies(
        val ref: String,
        val isIn: Boolean,
        val cardName: String,
        val requested: Int,
        val available: Int,
    ) : PlanError

    data class DuplicateCard(val ref: String, val isIn: Boolean) : PlanError

    data class MissingReason(val ref: String, val isIn: Boolean) : PlanError

    /** A best-of-one match has no sideboarding. */
    data object ChangesInBestOfOne : PlanError

    data object NoCandidates : PlanError
}

/** Things to know that do not prevent saving. */
sealed interface PlanWarning {
    data class Unbalanced(val totalIn: Int, val totalOut: Int) : PlanWarning

    data class UnknownFormatRules(val format: DeckFormat) : PlanWarning

    data object CommanderWithoutSideboard : PlanWarning

    data class MainDeckBelowMinimum(val size: Int, val minimum: Int) : PlanWarning

    data object NoChanges : PlanWarning

    data class SameCardInAndOut(val cardName: String) : PlanWarning

    /** The texts give percentages and there is no source they could be checked against. */
    data object UnverifiedPercentages : PlanWarning
}

/** A change whose card was found: the only form a plan is saved from. */
data class ResolvedChange(
    val card: SnapshotCard,
    val isIn: Boolean,
    val quantity: Int,
    val reason: String,
)

data class PlanValidation(
    val errors: List<PlanError>,
    val warnings: List<PlanWarning>,
    /** The changes that could be matched to cards; complete only if there are no [errors]. */
    val changes: List<ResolvedChange>,
) {
    val isValid: Boolean get() = errors.isEmpty()
    val totalIn: Int get() = changes.filter { it.isIn }.sumOf { it.quantity }
    val totalOut: Int get() = changes.filter { !it.isIn }.sumOf { it.quantity }
}

/**
 * Checks a recommendation against the snapshot of the current deck. Nothing is repaired: a wrong
 * reference or quantity is reported, never replaced by a card with a similar name.
 */
class SideboardRecommendationValidator @Inject constructor() {

    /** @param request built from the deck as it is now. */
    fun validate(draft: SideboardRecommendationDraft, request: SideboardRecommendationRequest): PlanValidation {
        val snapshot = request.snapshot
        val errors = mutableListOf<PlanError>()
        if (draft.schemaVersion != SCHEMA_VERSION) errors += PlanError.UnsupportedSchemaVersion(draft.schemaVersion)
        if (draft.deckFingerprint != snapshot.fingerprint) {
            errors += PlanError.FingerprintMismatch(snapshot.fingerprint, draft.deckFingerprint)
        }
        if (draft.matchupName.isBlank()) errors += PlanError.EmptyMatchupName
        if (!isSameFormat(draft.format, snapshot.format)) {
            errors += PlanError.FormatMismatch(snapshot.format.contractCode, draft.format)
        }
        if (draft.gamePlan.isBlank()) errors += PlanError.EmptyGamePlan
        val isBestOfOne = request.parameters.matchStructure == MatchStructure.BO1
        if (isBestOfOne && (draft.cardsIn.isNotEmpty() || draft.cardsOut.isNotEmpty())) {
            errors += PlanError.ChangesInBestOfOne
        }

        val changes = resolve(draft.cardsIn, isIn = true, request, errors) +
            resolve(draft.cardsOut, isIn = false, request, errors)

        return PlanValidation(errors, warnings(draft, request, changes), changes)
    }

    fun validate(result: DiscoveryResult, request: SideboardRecommendationRequest): List<PlanError> = buildList {
        val snapshot = request.snapshot
        if (result.schemaVersion != SCHEMA_VERSION) add(PlanError.UnsupportedSchemaVersion(result.schemaVersion))
        if (result.deckFingerprint != snapshot.fingerprint) {
            add(PlanError.FingerprintMismatch(snapshot.fingerprint, result.deckFingerprint))
        }
        if (!isSameFormat(result.format, snapshot.format)) {
            add(PlanError.FormatMismatch(snapshot.format.contractCode, result.format))
        }
        if (result.candidates.isEmpty()) add(PlanError.NoCandidates)
        if (result.candidates.any { it.name.isBlank() }) add(PlanError.EmptyMatchupName)
    }

    private fun resolve(
        recommended: List<RecommendedChange>,
        isIn: Boolean,
        request: SideboardRecommendationRequest,
        errors: MutableList<PlanError>,
    ): List<ResolvedChange> {
        val source = if (isIn) SnapshotSection.SIDEBOARD else SnapshotSection.MAINBOARD
        recommended.groupBy { it.cardRef }.filterValues { it.size > 1 }.keys
            .forEach { errors += PlanError.DuplicateCard(it, isIn) }
        return recommended.distinctBy { it.cardRef }.mapNotNull { change ->
            val card = request.snapshot.card(change.cardRef)
            if (change.reason.isBlank()) errors += PlanError.MissingReason(change.cardRef, isIn)
            // Duplicates are reported above; their copies are counted together here.
            val quantity = recommended.filter { it.cardRef == change.cardRef }.sumOf { it.quantity }
            val invalidQuantity = recommended.firstOrNull { it.cardRef == change.cardRef && it.quantity <= 0 }
            if (invalidQuantity != null) {
                errors += PlanError.NonPositiveQuantity(change.cardRef, isIn, invalidQuantity.quantity)
            }
            when {
                card == null -> {
                    errors += PlanError.UnknownCard(change.cardRef, isIn)
                    null
                }
                card.section != source -> {
                    errors += PlanError.WrongSection(change.cardRef, isIn, card.name, card.section)
                    null
                }
                quantity > card.quantity -> {
                    errors += PlanError.TooManyCopies(change.cardRef, isIn, card.name, quantity, card.quantity)
                    null
                }
                invalidQuantity != null -> null
                else -> ResolvedChange(card, isIn, quantity, change.reason)
            }
        }
    }

    private fun warnings(
        draft: SideboardRecommendationDraft,
        request: SideboardRecommendationRequest,
        changes: List<ResolvedChange>,
    ): List<PlanWarning> = buildList {
        val snapshot = request.snapshot
        val isBestOfOne = request.parameters.matchStructure == MatchStructure.BO1
        val totalIn = changes.filter { it.isIn }.sumOf { it.quantity }
        val totalOut = changes.filter { !it.isIn }.sumOf { it.quantity }
        if (totalIn != totalOut) add(PlanWarning.Unbalanced(totalIn, totalOut))
        when (val rules = SideboardRules.of(snapshot.format)) {
            is SideboardRules.Constructed -> {
                val size = snapshot.cardsOf(SnapshotSection.MAINBOARD).sumOf { it.quantity } + totalIn - totalOut
                if (changes.isNotEmpty() && size < rules.minimumMainDeck) {
                    add(PlanWarning.MainDeckBelowMinimum(size, rules.minimumMainDeck))
                }
            }
            SideboardRules.Commander -> add(PlanWarning.CommanderWithoutSideboard)
            SideboardRules.Unknown -> add(PlanWarning.UnknownFormatRules(snapshot.format))
        }
        if (!isBestOfOne && draft.cardsIn.isEmpty() && draft.cardsOut.isEmpty()) add(PlanWarning.NoChanges)
        val cameIn = changes.filter { it.isIn }.map { it.card.cardId }.toSet()
        changes.filter { !it.isIn && it.card.cardId in cameIn }
            .forEach { add(PlanWarning.SameCardInAndOut(it.card.name)) }
        val texts = listOf(draft.gamePlan, draft.notes) + draft.assumptions + changes.map { it.reason }
        if (draft.sources.isEmpty() && texts.any { PERCENTAGE.containsMatchIn(it) }) {
            add(PlanWarning.UnverifiedPercentages)
        }
    }

    /** `Pauper Commander`, `pauper_commander` and `PAUPER-COMMANDER` are the same format. */
    private fun isSameFormat(written: String, format: DeckFormat): Boolean {
        fun String.letters() = lowercase().filter { it.isLetterOrDigit() }
        return written.letters() == format.contractCode.letters()
    }

    private companion object {
        val PERCENTAGE = Regex("""\d\s?%""")
    }
}
