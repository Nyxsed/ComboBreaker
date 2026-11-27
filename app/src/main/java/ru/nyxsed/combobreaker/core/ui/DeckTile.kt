package ru.nyxsed.combobreaker.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.HighlightCard
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.model.DeckSummary

/** The mark of the active deck: a star and a word, so it never depends on color. */
@Composable
fun ActiveBadge(modifier: Modifier = Modifier) {
    StatusBadge(stringResource(R.string.deck_active), modifier, icon = Icons.Filled.Star)
}

/**
 * A deck in the library: its face at the left, then name, format, colors and counts. Compact, so
 * that a large library is quick to look through. The active deck is highlighted and marked.
 *
 * @param actions quick actions at the end of the card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeckTile(
    summary: DeckSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    val deck = summary.deck
    val tokens = MaterialTheme.tokens
    val content: @Composable ColumnScope.() -> Unit = {
        Row(verticalAlignment = Alignment.Top) {
            DeckFaceImage(
                faces = summary.faceCards,
                deckName = deck.name,
                width = 64.dp,
                modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, top = Spacing.s, bottom = Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    deck.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatBadge(deck.format)
                    ColorIdentityIndicator(summary.colorIdentity)
                    if (deck.isActive) ActiveBadge()
                }
                Text(
                    stringResource(
                        R.string.deck_tile_counts,
                        pluralStringResource(R.plurals.cards_count, summary.deckCardCount, summary.deckCardCount),
                        summary.sideboardCardCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (summary.commanderNames.isNotEmpty()) {
                    Text(
                        stringResource(R.string.deck_library_commanders, summary.commanderNames.joinToString(", ")),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    stringResource(
                        R.string.deck_library_source_and_date,
                        stringResource(deck.source.type.labelRes()),
                        deck.updatedAt.formatAsLocalDate(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = actions)
        }
    }
    if (deck.isActive) {
        HighlightCard(modifier = modifier.fillMaxWidth(), onClick = onClick, content = content)
    } else {
        ContentCard(modifier = modifier.fillMaxWidth(), onClick = onClick, content = content)
    }
}
