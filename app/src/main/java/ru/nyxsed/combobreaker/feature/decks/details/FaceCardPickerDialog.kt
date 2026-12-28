package ru.nyxsed.combobreaker.feature.decks.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSearchField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls

private data class FaceCardGroup(val board: DeckBoard, val cards: List<DeckCard>)

/**
 * Lets the user pick which card represents the deck. One tap saves the choice; choosing
 * "Automatic" restores the usual rules. Tokens and extra sections cannot represent a deck.
 */
@Composable
internal fun FaceCardPickerDialog(
    cards: List<DeckCard>,
    selectedCardIds: Set<Long>,
    onSelect: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(cards) { faceCardGroups(cards) }
    val needle = query.trim()
    val filtered = remember(groups, needle) {
        if (needle.isEmpty()) {
            groups
        } else {
            groups.mapNotNull { group ->
                group.cards
                    .filter { it.card.name.contains(needle, ignoreCase = true) }
                    .takeIf { it.isNotEmpty() }
                    ?.let { group.copy(cards = it) }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.deck_face_title)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(null) }
                        .padding(vertical = Spacing.xs)
                        .testTag(DeckDetailsTestTags.FACE_AUTO),
                ) {
                    Text(
                        stringResource(R.string.deck_face_auto),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.tokens.colors.textPrimary,
                    )
                    Text(
                        stringResource(R.string.deck_face_auto_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.tokens.colors.textSecondary,
                    )
                }
                if (groups.isNotEmpty()) {
                    ThemedSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.deck_face_search),
                        clearDescription = stringResource(R.string.deck_face_search_clear),
                        modifier = Modifier.padding(top = Spacing.s),
                    )
                }
                when {
                    groups.isEmpty() -> Text(
                        stringResource(R.string.deck_face_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.tokens.colors.textSecondary,
                        modifier = Modifier.padding(top = Spacing.s),
                    )
                    filtered.isEmpty() -> Text(
                        stringResource(R.string.deck_face_nothing_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.tokens.colors.textSecondary,
                        modifier = Modifier.padding(top = Spacing.s),
                    )
                    else -> LazyColumn(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .padding(top = Spacing.xs)
                            .testTag(DeckDetailsTestTags.FACE_LIST),
                    ) {
                        filtered.forEach { group ->
                            item(key = "face_board_${group.board}") {
                                Text(
                                    stringResource(group.board.labelRes()),
                                    style = MaterialTheme.tokens.typography.technicalLabel,
                                    color = MaterialTheme.tokens.colors.textSecondary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = Spacing.s, bottom = Spacing.xs),
                                )
                            }
                            items(group.cards, key = { "face_${group.board}_${it.card.id}" }) { deckCard ->
                                val selected = deckCard.card.id in selectedCardIds
                                CardListItem(
                                    cardName = deckCard.card.name,
                                    imageUrls = rememberCardImageUrls(deckCard.card.name, deckCard.printing),
                                    headline = stringResource(
                                        R.string.deck_details_card_line,
                                        deckCard.quantity,
                                        deckCard.card.name,
                                    ),
                                    manaCost = deckCard.card.manaCost,
                                    modifier = Modifier
                                        .clickable { onSelect(deckCard.card.id) }
                                        .testTag(DeckDetailsTestTags.faceCardOption(deckCard.card.id)),
                                    trailingContent = if (selected) {
                                        {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = stringResource(R.string.deck_face_current),
                                                tint = MaterialTheme.tokens.colors.primary,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.deck_face_close)) }
        },
    )
}

/** Eligible cards grouped by section in deck order, each card shown once in its first section. */
private fun faceCardGroups(cards: List<DeckCard>): List<FaceCardGroup> =
    cards
        .filter { DeckFaceCardSelector.isCandidate(it) }
        .sortedWith(compareBy<DeckCard> { it.board.ordinal }.thenBy { it.card.name.lowercase() }.thenBy { it.card.id })
        .distinctBy { it.card.id }
        .groupBy { it.board }
        .map { (board, groupCards) -> FaceCardGroup(board, groupCards) }
