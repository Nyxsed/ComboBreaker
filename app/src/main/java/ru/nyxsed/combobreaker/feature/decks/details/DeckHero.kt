package ru.nyxsed.combobreaker.feature.decks.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.deck.DeckColorIdentity
import ru.nyxsed.combobreaker.core.domain.deck.DeckStats
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFaceCard
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.ui.ColorIdentityIndicator
import ru.nyxsed.combobreaker.core.ui.DeckFaceImage
import ru.nyxsed.combobreaker.core.ui.FormatBadge
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDate
import ru.nyxsed.combobreaker.core.ui.labelRes

/**
 * The title of a deck: the large face card, shown whole, with the name and the facts. The art
 * behind it belongs to the page, see `ArtBackdrop`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeckHero(
    deck: Deck,
    faceCards: List<DeckFaceCard>,
    colorIdentity: Set<MtgColor>?,
    stats: DeckStats,
    onEdit: () -> Unit,
    onFaceCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.tokens
    val uriHandler = LocalUriHandler.current
    Box(
        modifier
            .fillMaxWidth()
            .testTag(DeckDetailsTestTags.HERO),
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .clickable(
                                onClickLabel = stringResource(R.string.deck_face_choose),
                                onClick = onFaceCardClick,
                            )
                            .testTag(DeckDetailsTestTags.FACE),
                    ) {
                        DeckFaceImage(faceCards, deck.name, width = 116.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        deck.source.externalUrl?.let { url ->
                            ThemedIconButton(onClick = { uriHandler.openUri(url) }) {
                                Icon(
                                    painterResource(R.drawable.ic_open_in_new),
                                    contentDescription = stringResource(R.string.deck_details_open_source),
                                    tint = tokens.colors.primary,
                                )
                            }
                        }
                        ThemedIconButton(onClick = onEdit, modifier = Modifier.testTag(DeckDetailsTestTags.EDIT)) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.deck_action_edit),
                                tint = tokens.colors.primary,
                            )
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        deck.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        FormatBadge(deck.format)
                        ColorIdentityIndicator(colorIdentity, symbolSize = 18.sp)
                    }
                    Text(
                        stringResource(
                            R.string.deck_tile_counts,
                            pluralStringResource(R.plurals.cards_count, stats.deckCards, stats.deckCards),
                            stats.sideboardCards,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textPrimary,
                    )
                    val source = stringResource(
                        R.string.deck_library_source_and_date,
                        stringResource(deck.source.type.labelRes()),
                        deck.updatedAt.formatAsLocalDate(),
                    )
                    val author = deck.source.author?.let { stringResource(R.string.deck_details_author, it) }
                    Text(
                        listOfNotNull(author, source).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textSecondary,
                    )
                }
            }
        }
    }
}

/** The figures and colors of a deck, from its card sections. */
internal fun DeckDetails.allCards() = boards.flatMap { section -> section.groups.flatMap { it.cards } }

internal fun DeckDetails.stats() = DeckStats.of(allCards())

internal fun DeckDetails.colorIdentity() = DeckColorIdentity.of(allCards())
