package ru.nyxsed.combobreaker.feature.decks.validation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.BadgeStyle
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.model.Legality

/** The issue as one sentence. */
@Composable
fun DeckIssue.text(): String = when (this) {
    is DeckIssue.TooFewCards -> pluralStringResource(R.plurals.issue_too_few_cards, have, have, minimum)
    is DeckIssue.WrongDeckSize -> pluralStringResource(R.plurals.issue_wrong_size, have, have, expected)
    is DeckIssue.SideboardTooLarge -> pluralStringResource(R.plurals.issue_sideboard_too_large, have, have, maximum)
    is DeckIssue.WrongCommanderCount ->
        if (minimum == maximum) {
            stringResource(R.string.issue_commanders_exact, have, minimum)
        } else {
            stringResource(R.string.issue_commanders_range, have, minimum, maximum)
        }
    is DeckIssue.WrongSignatureSpellCount -> stringResource(R.string.issue_signature_spell, have)
    is DeckIssue.TooManyCopies -> pluralStringResource(R.plurals.issue_copies, have, cardName, have, maximum)
    is DeckIssue.NotLegal -> stringResource(
        if (legality == Legality.BANNED) R.string.issue_banned else R.string.issue_not_legal,
        cardName,
    )
    is DeckIssue.RestrictedCopies -> pluralStringResource(R.plurals.issue_restricted, have, cardName, have)
    is DeckIssue.OutsideColorIdentity -> stringResource(R.string.issue_color_identity, cardName)
    is DeckIssue.UnverifiedCards -> pluralStringResource(
        R.plurals.issue_unverified,
        cardNames.size,
        cardNames.size,
        cardNames.take(MAX_NAMES).joinToString(", ") + if (cardNames.size > MAX_NAMES) ", …" else "",
    )
}

private const val MAX_NAMES = 6

/**
 * One small label that opens the details: the deck page stays quiet while the deck is fine.
 * With [alwaysShown] a clean deck says so (the editor wants it).
 */
@Composable
fun ValidationBadge(
    validation: DeckValidation,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    alwaysShown: Boolean = false,
) {
    if (validation.isClean && !alwaysShown) return
    val (text, style) = when {
        validation.isClean -> stringResource(R.string.validation_ok) to BadgeStyle.ACCENT
        validation.errors.isNotEmpty() -> stringResource(R.string.validation_errors, validation.errors.size) to BadgeStyle.WARNING
        else -> stringResource(R.string.validation_unchecked) to BadgeStyle.NEUTRAL
    }
    StatusBadge(text, modifier.clickable(onClick = onClick), style)
}

/** The details of a validation. */
@Composable
fun ValidationDialog(
    validation: DeckValidation,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.validation_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                if (validation.isClean) {
                    Text(stringResource(R.string.validation_ok_details), style = MaterialTheme.typography.bodyMedium)
                }
                validation.issues.forEach { issue ->
                    Text(
                        "• " + issue.text(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (issue.severity == IssueSeverity.ERROR) {
                            MaterialTheme.tokens.colors.error
                        } else {
                            MaterialTheme.tokens.colors.textSecondary
                        },
                    )
                }
            }
        },
        confirmButton = {
            TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.diff_close)) }
        },
    )
}
