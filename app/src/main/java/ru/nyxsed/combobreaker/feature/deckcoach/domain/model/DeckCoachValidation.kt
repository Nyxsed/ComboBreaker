package ru.nyxsed.combobreaker.feature.deckcoach.domain.model

/* What checking an analysis can find. */

/** The whole answer cannot be used. */
sealed interface CoachError {
    data class UnsupportedSchemaVersion(val version: Int) : CoachError
    data class FingerprintMismatch(val expected: String, val found: String) : CoachError
    data class FormatMismatch(val expected: String, val found: String) : CoachError
    data object EmptySummary : CoachError
    data object EmptyGamePlan : CoachError
}

/** The part of an analysis one rejected item belongs to. */
enum class CoachPart {
    KEY_CARD,
    WIN_CONDITION,
    VALUABLE_CARD,
    GOOD_HAND,
    BAD_HAND,
    MAIN_SUGGESTION,
    SIDE_SUGGESTION,
    SWAP,
    ALTERNATIVE_SIDEBOARD,
}

/** Why one item was left out of the analysis. */
sealed interface CoachIssue {
    data class UnknownCard(val ref: String) : CoachIssue
    data class HandSize(val found: Int) : CoachIssue
    data class NotInMainDeck(val name: String) : CoachIssue
    data class TooManyInHand(val name: String, val used: Int, val available: Int) : CoachIssue
    data object DuplicateCard : CoachIssue

    /** A card must be given by a reference or by a name, not both and not neither. */
    data object UnclearCard : CoachIssue

    /** Named as a card from outside the deck although the deck has it. */
    data class AlreadyInDeck(val name: String) : CoachIssue

    /** The kind of suggestion does not fit where the card is. */
    data class WrongSection(val name: String) : CoachIssue
    data object MissingQuantity : CoachIssue
    data class TooManyCopies(val name: String, val requested: Int, val available: Int) : CoachIssue
    data class OverCopyLimit(val name: String, val limit: Int) : CoachIssue

    /** An alternative sideboard with more cards than allowed: which to drop is not for the app to say. */
    data class SideboardTooLarge(val cards: Int, val limit: Int) : CoachIssue
    data object EmptyText : CoachIssue
    data class SameCard(val name: String) : CoachIssue
    data class CardNotFound(val name: String) : CoachIssue
    data class NotLegal(val name: String) : CoachIssue
    data class OutsideColorIdentity(val name: String) : CoachIssue
}

/** @param label what the item was, as far as it can be told. */
data class RejectedItem(val part: CoachPart, val label: String, val issue: CoachIssue)

/** Worth knowing; the analysis can still be saved. */
sealed interface CoachWarning {
    data class SummaryLength(val sentences: Int) : CoachWarning
    data class FewGoodHands(val count: Int) : CoachWarning
    data object NoKeyCards : CoachWarning
    data object UnverifiedPercentages : CoachWarning
    data class SmallMainDeck(val size: Int) : CoachWarning
    data class UnverifiedCards(val count: Int) : CoachWarning
}

/** @param report what passed the checks; `null` when [errors] block the whole answer. */
data class CoachValidation(
    val report: DeckCoachReport?,
    val errors: List<CoachError> = emptyList(),
    val rejected: List<RejectedItem> = emptyList(),
    val warnings: List<CoachWarning> = emptyList(),
) {
    val isValid: Boolean get() = report != null && errors.isEmpty()
}
