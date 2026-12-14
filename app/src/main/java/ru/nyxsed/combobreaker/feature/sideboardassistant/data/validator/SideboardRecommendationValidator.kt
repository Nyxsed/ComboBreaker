package ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator

import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.DISCOVERY_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.PLAN_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DiscoveryResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RecommendedChange
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRules
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.contractCode
import javax.inject.Inject

/** Why a result cannot be saved. Errors of a plan name the play order they are about. */
sealed interface PlanError {
    data class UnsupportedSchemaVersion(val version: Int) : PlanError

    /** The answer was made for another version of the deck, or for another request. */
    data class FingerprintMismatch(val expected: String, val found: String) : PlanError

    data object EmptyMatchupName : PlanError

    data class FormatMismatch(val expected: String, val found: String) : PlanError

    data class EmptyGamePlan(val order: PlayOrder) : PlanError

    data class UnknownCard(val order: PlayOrder, val ref: String, val isIn: Boolean) : PlanError

    /** IN must come from the sideboard, OUT from the main deck. */
    data class WrongSection(
        val order: PlayOrder,
        val ref: String,
        val isIn: Boolean,
        val cardName: String,
        val section: SnapshotSection,
    ) : PlanError

    data class NonPositiveQuantity(val order: PlayOrder, val ref: String, val isIn: Boolean, val quantity: Int) :
        PlanError

    data class TooManyCopies(
        val order: PlayOrder,
        val ref: String,
        val isIn: Boolean,
        val cardName: String,
        val requested: Int,
        val available: Int,
    ) : PlanError

    data class DuplicateCard(val order: PlayOrder, val ref: String, val isIn: Boolean) : PlanError

    data class MissingReason(val order: PlayOrder, val ref: String, val isIn: Boolean) : PlanError

    data object NoCandidates : PlanError
}

/** Things to know that do not prevent saving. */
sealed interface PlanWarning {
    data class Unbalanced(val order: PlayOrder, val totalIn: Int, val totalOut: Int) : PlanWarning

    data class UnknownFormatRules(val format: DeckFormat) : PlanWarning

    data object CommanderWithoutSideboard : PlanWarning

    data class MainDeckBelowMinimum(val order: PlayOrder, val size: Int, val minimum: Int) : PlanWarning

    data class NoChanges(val order: PlayOrder) : PlanWarning

    data class SameCardInAndOut(val order: PlayOrder, val cardName: String) : PlanWarning

    /** The plan takes out a card the player marked as one that never leaves the main deck. */
    data class ProtectedCardRemoved(val order: PlayOrder, val cardName: String, val quantity: Int) : PlanWarning

    /** The texts give percentages and there is no source they could be checked against. */
    data object UnverifiedPercentages : PlanWarning
}

/** A change whose card was found: the only form a plan is saved from. */
data class ResolvedChange(
    val card: SnapshotCard,
    val isIn: Boolean,
    val quantity: Int,
    val reason: String,
    val playOrder: PlayOrder,
)

data class PlanValidation(
    val errors: List<PlanError>,
    val warnings: List<PlanWarning>,
    /** The changes of both play orders that could be matched to cards; complete only without [errors]. */
    val changes: List<ResolvedChange>,
) {
    val isValid: Boolean get() = errors.isEmpty()

    fun changes(order: PlayOrder): List<ResolvedChange> = changes.filter { it.playOrder == order }
    fun totalIn(order: PlayOrder): Int = changes(order).filter { it.isIn }.sumOf { it.quantity }
    fun totalOut(order: PlayOrder): Int = changes(order).filter { !it.isIn }.sumOf { it.quantity }
}

/**
 * Checks a recommendation against the snapshot of the current deck. Nothing is repaired: a wrong
 * reference or quantity is reported, never replaced by a card with a similar name. The plans of
 * both play orders are checked, each on its own.
 */
class SideboardRecommendationValidator @Inject constructor() {

    /** @param request built from the deck as it is now. */
    fun validate(draft: SideboardRecommendationDraft, request: SideboardRecommendationRequest): PlanValidation {
        val snapshot = request.snapshot
        val errors = mutableListOf<PlanError>()
        if (draft.schemaVersion != PLAN_SCHEMA_VERSION) {
            errors += PlanError.UnsupportedSchemaVersion(draft.schemaVersion)
        }
        if (draft.deckFingerprint != snapshot.fingerprint) {
            errors += PlanError.FingerprintMismatch(snapshot.fingerprint, draft.deckFingerprint)
        }
        if (draft.matchupName.isBlank()) errors += PlanError.EmptyMatchupName
        if (!isSameFormat(draft.format, snapshot.format)) {
            errors += PlanError.FormatMismatch(snapshot.format.contractCode, draft.format)
        }

        val changes = PlayOrder.entries.flatMap { order ->
            val variant = draft.variant(order)
            if (variant.gamePlan.isBlank()) errors += PlanError.EmptyGamePlan(order)
            resolve(variant.cardsIn, isIn = true, order, request, errors) +
                resolve(variant.cardsOut, isIn = false, order, request, errors)
        }

        return PlanValidation(errors, warnings(draft, request, changes), changes)
    }

    fun validate(result: DiscoveryResult, request: SideboardRecommendationRequest): List<PlanError> = buildList {
        val snapshot = request.snapshot
        if (result.schemaVersion != DISCOVERY_SCHEMA_VERSION) {
            add(PlanError.UnsupportedSchemaVersion(result.schemaVersion))
        }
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
        order: PlayOrder,
        request: SideboardRecommendationRequest,
        errors: MutableList<PlanError>,
    ): List<ResolvedChange> {
        val source = if (isIn) SnapshotSection.SIDEBOARD else SnapshotSection.MAINBOARD
        recommended.groupBy { it.cardRef }.filterValues { it.size > 1 }.keys
            .forEach { errors += PlanError.DuplicateCard(order, it, isIn) }
        return recommended.distinctBy { it.cardRef }.mapNotNull { change ->
            val card = request.snapshot.card(change.cardRef)
            if (change.reason.isBlank()) errors += PlanError.MissingReason(order, change.cardRef, isIn)
            // Duplicates are reported above; their copies are counted together here.
            val quantity = recommended.filter { it.cardRef == change.cardRef }.sumOf { it.quantity }
            val invalidQuantity = recommended.firstOrNull { it.cardRef == change.cardRef && it.quantity <= 0 }
            if (invalidQuantity != null) {
                errors += PlanError.NonPositiveQuantity(order, change.cardRef, isIn, invalidQuantity.quantity)
            }
            when {
                card == null -> {
                    errors += PlanError.UnknownCard(order, change.cardRef, isIn)
                    null
                }
                card.section != source -> {
                    errors += PlanError.WrongSection(order, change.cardRef, isIn, card.name, card.section)
                    null
                }
                quantity > card.quantity -> {
                    errors += PlanError.TooManyCopies(order, change.cardRef, isIn, card.name, quantity, card.quantity)
                    null
                }
                invalidQuantity != null -> null
                else -> ResolvedChange(card, isIn, quantity, change.reason, order)
            }
        }
    }

    private fun warnings(
        draft: SideboardRecommendationDraft,
        request: SideboardRecommendationRequest,
        changes: List<ResolvedChange>,
    ): List<PlanWarning> = buildList {
        val snapshot = request.snapshot
        val rules = SideboardRules.of(snapshot.format)
        when (rules) {
            is SideboardRules.Constructed -> Unit
            SideboardRules.Commander -> add(PlanWarning.CommanderWithoutSideboard)
            SideboardRules.Unknown -> add(PlanWarning.UnknownFormatRules(snapshot.format))
        }
        PlayOrder.entries.forEach { order ->
            val variant = draft.variant(order)
            val own = changes.filter { it.playOrder == order }
            val totalIn = own.filter { it.isIn }.sumOf { it.quantity }
            val totalOut = own.filter { !it.isIn }.sumOf { it.quantity }
            if (totalIn != totalOut) add(PlanWarning.Unbalanced(order, totalIn, totalOut))
            if (rules is SideboardRules.Constructed) {
                val size = snapshot.cardsOf(SnapshotSection.MAINBOARD).sumOf { it.quantity } + totalIn - totalOut
                if (own.isNotEmpty() && size < rules.minimumMainDeck) {
                    add(PlanWarning.MainDeckBelowMinimum(order, size, rules.minimumMainDeck))
                }
            }
            if (variant.cardsIn.isEmpty() && variant.cardsOut.isEmpty()) add(PlanWarning.NoChanges(order))
            own.filter { !it.isIn && it.card.isProtected }
                .forEach { add(PlanWarning.ProtectedCardRemoved(order, it.card.name, it.quantity)) }
            val cameIn = own.filter { it.isIn }.map { it.card.cardId }.toSet()
            own.filter { !it.isIn && it.card.cardId in cameIn }
                .forEach { add(PlanWarning.SameCardInAndOut(order, it.card.name)) }
        }
        val texts = PlayOrder.entries.map { draft.variant(it).gamePlan } + draft.notes + draft.assumptions +
            changes.map { it.reason }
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
