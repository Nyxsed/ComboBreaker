package ru.nyxsed.combobreaker.feature.matchups.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.InfoCard
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SparklesIcon
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardSummary

/** How many of the most taken-out cards are listed; the rest is only counted. */
private const val MAX_TAKEN_OUT_SHOWN = 5

/** Summary of the sideboard use across the deck's matchups, above their list. */
@Composable
fun SideboardSummaryCard(
    summary: SideboardSummary,
    onAdvice: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    InfoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(MatchupListTestTags.SUMMARY),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(
                stringResource(R.string.sideboard_summary_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            if (summary.hasSideboard) {
                SummarySection(stringResource(R.string.sideboard_summary_in)) {
                    if (summary.broughtIn.isEmpty()) {
                        SummaryLine(stringResource(R.string.sideboard_summary_in_empty))
                    } else {
                        summary.broughtIn.forEach { use ->
                            CountLine(
                                name = use.name,
                                count = pluralStringResource(
                                    R.plurals.sideboard_summary_in_matchups,
                                    use.matchupCount,
                                    use.matchupCount,
                                ),
                            )
                        }
                    }
                }
                SummarySection(stringResource(R.string.sideboard_summary_unused)) {
                    if (summary.unused.isEmpty()) {
                        SummaryLine(stringResource(R.string.sideboard_summary_unused_empty))
                    } else {
                        summary.unused.forEach { use ->
                            Text(use.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            SummarySection(stringResource(R.string.sideboard_summary_out)) {
                if (summary.takenOut.isEmpty()) {
                    SummaryLine(stringResource(R.string.sideboard_summary_out_empty))
                } else {
                    summary.takenOut.take(MAX_TAKEN_OUT_SHOWN).forEach { use ->
                        CountLine(
                            name = use.name,
                            count = pluralStringResource(
                                R.plurals.sideboard_summary_in_matchups,
                                use.matchupCount,
                                use.matchupCount,
                            ),
                        )
                    }
                    val rest = summary.takenOut.size - MAX_TAKEN_OUT_SHOWN
                    if (rest > 0) {
                        SummaryLine(stringResource(R.string.sideboard_summary_out_more, rest))
                    }
                }
            }
            if (summary.hasSideboard && onAdvice != null) {
                SecondaryButton(
                    onClick = onAdvice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MatchupListTestTags.ADVICE),
                ) {
                    Icon(SparklesIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(Spacing.s))
                    Text(stringResource(R.string.sideboard_advice_action))
                }
            }
        }
    }
}

@Composable
private fun SummarySection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            title,
            style = MaterialTheme.tokens.typography.technicalLabel,
            color = MaterialTheme.tokens.colors.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun CountLine(name: String, count: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            count,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.tokens.colors.textSecondary,
        )
    }
}

@Composable
private fun SummaryLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.tokens.colors.textSecondary,
    )
}
