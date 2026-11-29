package ru.nyxsed.combobreaker.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.HighlightCard
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedRadioButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.model.DeckSummary

/*
 * Showing and choosing the active deck, shared by play mode, the card finder and combos.
 */

/**
 * The block of the active deck: its face, name, format, colors and a button to switch to another
 * deck. The one look of the active deck on every screen that works with it.
 *
 * @param onOpenDeck a tap on the block opens the page of the deck.
 * @param compact a lower block for a screen whose list matters more: a smaller picture and name,
 *   the card count beside the format and no "Active deck" label.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveDeckCard(
    deck: DeckSummary,
    onSwitchDeck: () -> Unit,
    switchTestTag: String,
    onOpenDeck: (deckId: Long) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    HighlightCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ActiveDeckTestTags.BLOCK),
        onClick = { onOpenDeck(deck.deck.id) },
        glows = true,
    ) {
        Row(
            modifier = Modifier.padding(if (compact) Spacing.s else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) Spacing.s else 12.dp),
        ) {
            DeckFaceImage(deck.faceCards, deck.deck.name, width = if (compact) 40.dp else 64.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (!compact) {
                    Text(
                        stringResource(R.string.deck_picker_active),
                        style = MaterialTheme.tokens.typography.technicalLabel,
                        color = MaterialTheme.tokens.colors.primary,
                    )
                }
                Text(
                    deck.deck.name,
                    style = if (compact) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatBadge(deck.deck.format)
                    ColorIdentityIndicator(deck.colorIdentity)
                    if (compact) CardCount(deck.deckCardCount)
                }
                if (!compact) CardCount(deck.deckCardCount)
            }
            SecondaryButton(onClick = onSwitchDeck, modifier = Modifier.testTag(switchTestTag)) {
                Text(stringResource(R.string.deck_picker_switch))
            }
        }
    }
}

@Composable
private fun CardCount(count: Int) {
    Text(pluralStringResource(R.plurals.cards_count, count, count), style = MaterialTheme.typography.bodySmall)
}

object ActiveDeckTestTags {
    const val BLOCK = "active_deck_block"
}

/** Full-screen list shown while no deck is active. */
@Composable
fun DeckChoiceList(
    decks: List<DeckSummary>,
    onDeckSelected: (deckId: Long) -> Unit,
    deckTestTag: (deckId: Long) -> String,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        item(key = "title") {
            Text(stringResource(R.string.deck_picker_title), style = MaterialTheme.typography.titleLarge)
        }
        items(decks, key = { it.deck.id }) { summary ->
            BigChoice(
                title = summary.deck.name,
                titleMaxLines = 1,
                subtitle = deckSubtitle(summary),
                onClick = { onDeckSelected(summary.deck.id) },
                modifier = Modifier.testTag(deckTestTag(summary.deck.id)),
                leading = { DeckFaceImage(summary.faceCards, summary.deck.name, width = 48.dp) },
            )
        }
    }
}

@Composable
fun SwitchDeckDialog(
    decks: List<DeckSummary>,
    activeDeckId: Long?,
    onDeckSelected: (deckId: Long) -> Unit,
    onDismiss: () -> Unit,
    deckTestTag: (deckId: Long) -> String,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.deck_picker_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                decks.forEach { summary ->
                    val isActive = summary.deck.id == activeDeckId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = isActive,
                                role = Role.RadioButton,
                                onClick = { onDeckSelected(summary.deck.id) },
                            )
                            .testTag(deckTestTag(summary.deck.id))
                            .padding(vertical = Spacing.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    ) {
                        ThemedRadioButton(selected = isActive, onClick = null)
                        DeckFaceImage(summary.faceCards, summary.deck.name, width = 40.dp)
                        Column {
                            Text(
                                summary.deck.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(deckSubtitle(summary), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun GoToDecksButton(onClick: () -> Unit) {
    PrimaryButton(onClick = onClick) { Text(stringResource(R.string.action_go_to_decks)) }
}

/** A large, easy to hit option with big text. */
@Composable
fun BigChoice(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    warning: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    titleMaxLines: Int = Int.MAX_VALUE,
) {
    ContentCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .heightIn(min = 72.dp)
                .padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                Box(Modifier.padding(end = Spacing.m)) { leading() }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                warning?.invoke()
            }
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
        }
    }
}

@Composable
private fun deckSubtitle(summary: DeckSummary): String = stringResource(
    R.string.deck_details_format_and_source,
    stringResource(summary.deck.format.labelRes()),
    pluralStringResource(R.plurals.cards_count, summary.deckCardCount, summary.deckCardCount),
)
