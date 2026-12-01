package ru.nyxsed.combobreaker.feature.deckcoach.presentation.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachError
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachIssue
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachPart
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachWarning
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RejectedItem
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestionKind

/* User-facing texts of the coach's values. */

@StringRes
fun SuggestionKind.labelRes(): Int = when (this) {
    SuggestionKind.ADD -> R.string.coach_kind_add
    SuggestionKind.INCREASE -> R.string.coach_kind_increase
    SuggestionKind.DECREASE -> R.string.coach_kind_decrease
    SuggestionKind.CUT -> R.string.coach_kind_cut
}

@StringRes
private fun CoachPart.labelRes(): Int = when (this) {
    CoachPart.KEY_CARD -> R.string.coach_part_key_card
    CoachPart.WIN_CONDITION -> R.string.coach_part_win_condition
    CoachPart.VALUABLE_CARD -> R.string.coach_part_valuable_card
    CoachPart.GOOD_HAND -> R.string.coach_part_good_hand
    CoachPart.BAD_HAND -> R.string.coach_part_bad_hand
    CoachPart.MAIN_SUGGESTION -> R.string.coach_part_main_suggestion
    CoachPart.OPEN_SIDEBOARD -> R.string.coach_sideboard_open
    CoachPart.LOCAL_SIDEBOARD -> R.string.coach_sideboard_local
}

@Composable
fun coachErrorText(error: CoachError): String = when (error) {
    is CoachError.UnsupportedSchemaVersion -> stringResource(R.string.coach_error_version, error.version)
    is CoachError.FingerprintMismatch -> stringResource(R.string.coach_error_fingerprint)
    is CoachError.FormatMismatch -> stringResource(R.string.coach_error_format, error.found, error.expected)
    CoachError.EmptySummary -> stringResource(R.string.coach_error_summary)
    CoachError.EmptyGamePlan -> stringResource(R.string.coach_error_game_plan)
}

@Composable
private fun coachIssueText(issue: CoachIssue): String = when (issue) {
    is CoachIssue.UnknownCard -> stringResource(R.string.coach_issue_unknown_card, issue.ref)
    is CoachIssue.HandSize -> stringResource(R.string.coach_issue_hand_size, issue.found)
    is CoachIssue.NotInMainDeck -> stringResource(R.string.coach_issue_not_main, issue.name)
    is CoachIssue.TooManyInHand ->
        stringResource(R.string.coach_issue_too_many_in_hand, issue.name, issue.used, issue.available)
    CoachIssue.DuplicateCard -> stringResource(R.string.coach_issue_duplicate)
    CoachIssue.UnclearCard -> stringResource(R.string.coach_issue_unclear)
    is CoachIssue.AlreadyInDeck -> stringResource(R.string.coach_issue_already_in_deck, issue.name)
    is CoachIssue.WrongSection -> stringResource(R.string.coach_issue_wrong_section, issue.name)
    CoachIssue.MissingQuantity -> stringResource(R.string.coach_issue_quantity)
    is CoachIssue.TooManyCopies ->
        stringResource(R.string.coach_issue_too_many_copies, issue.name, issue.requested, issue.available)
    is CoachIssue.OverCopyLimit -> stringResource(R.string.coach_issue_copy_limit, issue.name, issue.limit)
    is CoachIssue.SideboardTooLarge ->
        stringResource(R.string.coach_issue_sideboard_too_large, issue.cards, issue.limit)
    CoachIssue.EmptyText -> stringResource(R.string.coach_issue_empty)
    is CoachIssue.BadReplacement -> stringResource(R.string.coach_issue_replacement, issue.name)
    is CoachIssue.SameCard -> stringResource(R.string.coach_issue_same_card, issue.name)
    is CoachIssue.CardNotFound -> stringResource(R.string.coach_issue_not_found, issue.name)
    is CoachIssue.NotLegal -> stringResource(R.string.coach_issue_not_legal, issue.name)
    is CoachIssue.OutsideColorIdentity -> stringResource(R.string.coach_issue_color_identity, issue.name)
}

/** One line: which part of the answer was left out, and why. */
@Composable
fun rejectedItemText(item: RejectedItem): String {
    val part = stringResource(item.part.labelRes())
    val what = if (item.label.isBlank()) part else stringResource(R.string.coach_rejected_item, part, item.label)
    return stringResource(R.string.coach_rejected_line, what, coachIssueText(item.issue))
}

@Composable
fun coachWarningText(warning: CoachWarning): String = when (warning) {
    is CoachWarning.SummaryLength -> stringResource(R.string.coach_warning_summary, warning.sentences)
    is CoachWarning.FewGoodHands -> stringResource(R.string.coach_warning_few_hands, warning.count)
    CoachWarning.NoKeyCards -> stringResource(R.string.coach_warning_no_key_cards)
    CoachWarning.UnverifiedPercentages -> stringResource(R.string.coach_warning_percentages)
    is CoachWarning.SmallMainDeck -> stringResource(R.string.coach_warning_small_deck, warning.size)
    is CoachWarning.UnverifiedCards ->
        pluralStringResource(R.plurals.coach_warning_unverified, warning.count, warning.count)
    is CoachWarning.IncompleteSideboard -> stringResource(
        R.string.coach_warning_incomplete_sideboard,
        stringResource(warning.part.labelRes()),
        warning.cards,
        warning.size,
    )
}
