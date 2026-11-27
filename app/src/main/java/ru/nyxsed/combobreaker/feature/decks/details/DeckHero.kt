package ru.nyxsed.combobreaker.feature.decks.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.effect.themeGlow
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.deck.DeckColorIdentity
import ru.nyxsed.combobreaker.core.domain.deck.DeckStats
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFaceCard
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.ui.ActiveBadge
import ru.nyxsed.combobreaker.core.ui.ColorIdentityIndicator
import ru.nyxsed.combobreaker.core.ui.DeckFaceImage
import ru.nyxsed.combobreaker.core.ui.FormatBadge
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDate
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls

/** Enlargement of the art behind the title, and which part of the card stays in view. */
private const val ART_SCALE = 1.35f
private const val ART_VERTICAL_BIAS = -0.55f

/**
 * The title of a deck: the large face card with the name and the facts, over an enlarged,
 * half-transparent copy of that picture seen through the theme's gradient. The face card itself
 * is shown whole and untouched.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeckHero(
    deck: Deck,
    faceCards: List<DeckFaceCard>,
    colorIdentity: Set<MtgColor>?,
    stats: DeckStats,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.tokens
    val uriHandler = LocalUriHandler.current
    Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .testTag(DeckDetailsTestTags.HERO),
    ) {
        faceCards.firstOrNull()?.let { face ->
            AsyncImage(
                model = rememberCardImageUrls(face.name, face.printing).firstOrNull(),
                // Decoration only: the face card in front is what gets described.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, ART_VERTICAL_BIAS),
                alpha = tokens.effects.headerArtAlpha,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = ART_SCALE
                        scaleY = ART_SCALE
                    },
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(tokens.effects.headerOverlay)),
        )
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.Bottom) {
                DeckFaceImage(faceCards, deck.name, width = 116.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        deck.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.colors.textPrimary,
                        maxLines = 4,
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
                        if (deck.isActive) ActiveBadge()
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
            deck.source.externalUrl?.let { url ->
                TertiaryButton(onClick = { uriHandler.openUri(url) }) {
                    Text(stringResource(R.string.deck_details_open_source))
                }
            }
        }
    }
}

/** The main figures of the deck, at the bottom of its card list. */
@Composable
internal fun DeckStatsBar(stats: DeckStats, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.colors.surfaceElevated)
            .padding(horizontal = Spacing.s, vertical = 6.dp)
            .testTag(DeckDetailsTestTags.STATS),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Figure(R.string.deck_stat_deck, stats.deckCards.toString(), isKey = true)
        Figure(R.string.deck_stat_sideboard, stats.sideboardCards.toString())
        stats.lands?.let { Figure(R.string.deck_stat_lands, it.toString()) }
        stats.creatures?.let { Figure(R.string.deck_stat_creatures, it.toString()) }
        stats.averageManaValue?.let {
            val locale = LocalConfiguration.current.locales[0]
            Figure(R.string.deck_stat_mana_value, String.format(locale, "%.1f", it))
        }
    }
}

@Composable
private fun Figure(label: Int, value: String, isKey: Boolean = false) {
    val tokens = MaterialTheme.tokens
    Column(
        // The caption and the number are read as one.
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = if (isKey) tokens.colors.primary else tokens.colors.textPrimary,
            modifier = if (isKey) {
                Modifier
                    .themeGlow(tokens.shapes.badge, radius = 3.dp, strength = 0.8f)
                    .padding(horizontal = 6.dp)
            } else {
                Modifier
            },
        )
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.colors.textSecondary,
        )
    }
}

/** The figures and colors of a deck, from its card sections. */
internal fun DeckDetails.allCards() = boards.flatMap { section -> section.groups.flatMap { it.cards } }

internal fun DeckDetails.stats() = DeckStats.of(allCards())

internal fun DeckDetails.colorIdentity() = DeckColorIdentity.of(allCards())
