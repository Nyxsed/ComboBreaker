package ru.nyxsed.combobreaker.feature.decks.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.ui.LocalCardImageSource
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.mana.ManaCost
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.rarityLabelRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.decks.details.printingLabel

object CardDetailsTestTags {
    const val IMAGE = "card_details_image"
    const val TEXT = "card_details_text"
    const val POWER_TOUGHNESS = "card_details_power_toughness"
    const val SCRYFALL = "card_details_scryfall"
    const val NO_FIGURES = "card_details_no_figures"
}

private val PictureWidth = 148.dp

/** How far the picture reaches below the colored banner. */
private val PictureOverhang = 48.dp

private const val ART_SCALE = 1.35f
private const val ART_VERTICAL_BIAS = -0.55f

@Composable
fun CardDetailsScreen(
    onNavigateBack: () -> Unit,
    viewModel: CardDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CardDetailsContent(state = state, onNavigateBack = onNavigateBack, onRetry = viewModel::onRetry)
}

/**
 * One card, compact, as on a deck building site: a banner of its art with the name, cost and type
 * next to the whole picture, then the text of the card and the places it has in the deck.
 */
@Composable
fun CardDetailsContent(
    state: UiState<CardDetails>,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
) {
    // The name of the card is the large title of the page, so the bar does not repeat it.
    ScreenScaffold(title = stringResource(R.string.card_details_title), onNavigateBack = onNavigateBack) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state, modifier = modifier, onRetry = onRetry) { details ->
            Column(modifier.verticalScroll(rememberScrollState())) {
                val printing = details.entries.map { it.printing }.firstOrNull { !it.isUnknown }
                    ?: CardPrinting.Unknown
                CardBanner(details, printing)
                Column(
                    Modifier.padding(Spacing.m),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    CardRules(details, printing)
                    HorizontalDivider()
                    DeckPlaces(details)
                    ScryfallLink(details.card.name, printing)
                }
            }
        }
    }
}

/**
 * The banner: an enlarged, half-transparent copy of the card seen through the theme's gradient,
 * with the facts of the card beside its picture. The picture itself is shown whole and untouched.
 */
@Composable
private fun CardBanner(details: CardDetails, printing: CardPrinting) {
    val tokens = MaterialTheme.tokens
    val sourceUrls = rememberCardImageUrls(details.card.name, printing)
    // A card outside the deck: the combo database's picture is of that very card.
    val urls = listOfNotNull(details.comboImageUrl) + sourceUrls
    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .matchParentSize()
                .padding(bottom = PictureOverhang)
                .clipToBounds(),
        ) {
            AsyncImage(
                model = urls.firstOrNull(),
                // Decoration only: the picture in front is what gets described.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, ART_VERTICAL_BIAS),
                alpha = tokens.effects.headerArtAlpha,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = ART_SCALE
                        scaleY = ART_SCALE
                    },
            )
            Box(
                Modifier
                    .fillMaxSize()
                    // Without the last step: the banner ends with its own edge, not in the page.
                    .background(Brush.verticalGradient(tokens.effects.headerOverlay.dropLast(1))),
            )
        }
        Row(
            modifier = Modifier.padding(start = Spacing.m, end = Spacing.m, top = Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CardImage(
                urls = urls,
                cardName = details.card.name,
                modifier = Modifier
                    .width(PictureWidth)
                    .testTag(CardDetailsTestTags.IMAGE),
                allowRetry = true,
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(top = Spacing.s, bottom = PictureOverhang),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(
                    details.card.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.colors.textPrimary,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                details.card.manaCost?.takeIf { it.isNotBlank() }?.let { ManaCost(it, symbolSize = 22.sp) }
                details.card.typeLine?.let {
                    Text(it, style = MaterialTheme.typography.bodyLarge, color = tokens.colors.textPrimary)
                }
            }
        }
    }
}

/** The rules text, the flavor text and the figures, in the order a card prints them. */
@Composable
private fun CardRules(details: CardDetails, printing: CardPrinting) {
    val card = details.card
    val tokens = MaterialTheme.tokens
    val figures = if (card.power != null && card.toughness != null) "${card.power} / ${card.toughness}" else null
    // A card outside the deck has only what the combo database told: nothing is missing from an import.
    if (card.oracleText == null && card.typeLine == null && details.entries.isNotEmpty()) {
        Text(stringResource(R.string.card_details_no_data), style = MaterialTheme.typography.bodyMedium)
    }
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            card.oracleText?.let {
                ManaText(
                    it,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.testTag(CardDetailsTestTags.TEXT),
                )
            }
            printing.flavorText?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = tokens.colors.textSecondary,
                )
            }
        }
    }
    figures?.let {
        Text(
            it,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.End,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(CardDetailsTestTags.POWER_TOUGHNESS),
        )
    }
    // Decks imported before the app kept the figures have none until they are updated.
    val hasFigures = card.typeLine?.let { type -> TYPES_WITH_FIGURES.any { it in type } } == true
    if (figures == null && hasFigures && details.entries.isNotEmpty()) {
        Text(
            stringResource(R.string.card_details_no_figures),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
            modifier = Modifier.testTag(CardDetailsTestTags.NO_FIGURES),
        )
    }
}

private val TYPES_WITH_FIGURES = listOf("Creature", "Vehicle")

/** Where the deck has the card, and which printing: one line for each section. */
@Composable
private fun DeckPlaces(details: CardDetails) {
    if (details.entries.isEmpty()) {
        Text(stringResource(R.string.card_details_not_in_deck), style = MaterialTheme.typography.bodyMedium)
        return
    }
    details.entries.forEach { entry ->
        Column {
            Text(
                stringResource(R.string.card_details_quantity, stringResource(entry.board.labelRes()), entry.quantity),
                style = MaterialTheme.typography.titleSmall,
            )
            val printing = entry.printing
            val rarity = printing.rarity?.let { value -> rarityLabelRes(value)?.let { stringResource(it) } ?: value }
            val line = listOfNotNull(printing.setName, printingLabel(printing), rarity).joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.tokens.colors.textSecondary,
                )
            }
        }
    }
}

/** The page of the card on Scryfall: of the printing the deck lists, if it is known. */
@Composable
private fun ScryfallLink(cardName: String, printing: CardPrinting) {
    val url = LocalCardImageSource.current.pageUrl(cardName, printing) ?: return
    val uriHandler = LocalUriHandler.current
    SecondaryButton(
        // A device without a browser only does nothing.
        onClick = { runCatching { uriHandler.openUri(url) } },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(CardDetailsTestTags.SCRYFALL),
    ) {
        Text(stringResource(R.string.card_details_open_scryfall))
    }
}

@Preview(showBackground = true)
@Composable
private fun CardDetailsPreview() {
    val card = Card(
        1,
        "Wellwisher",
        manaCost = "{1}{G}",
        typeLine = "Creature — Elf",
        oracleText = "{T}: You gain 1 life for each Elf on the battlefield.",
        power = "1",
        toughness = "1",
    )
    ComboBreakerTheme {
        CardDetailsContent(
            state = UiState.Success(
                CardDetails(card, listOf(DeckCard(card, 4, DeckBoard.MAIN, CardPrinting(setCode = "ONS", collectorNumber = "300")))),
            ),
            onNavigateBack = {},
            onRetry = {},
        )
    }
}
