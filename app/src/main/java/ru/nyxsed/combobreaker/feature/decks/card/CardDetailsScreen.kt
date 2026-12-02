package ru.nyxsed.combobreaker.feature.decks.card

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ArtBackdrop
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
import ru.nyxsed.combobreaker.core.model.PlayOrder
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
    const val TYPE_LINE = "card_details_type_line"
    const val POWER_TOUGHNESS = "card_details_power_toughness"
    const val SCRYFALL = "card_details_scryfall"
    const val NO_FIGURES = "card_details_no_figures"
    const val RULING = "card_details_ruling"
    const val RULINGS_HINT = "card_details_rulings_hint"
    const val MATCHUPS = "card_details_matchups"
}

private val PictureWidth = 148.dp

@Composable
fun CardDetailsScreen(
    onNavigateBack: () -> Unit,
    viewModel: CardDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prices by viewModel.prices.collectAsStateWithLifecycle()
    CardDetailsContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onRetry = viewModel::onRetry,
        prices = prices,
        onFindPrices = viewModel::onFindPrices,
    )
}

/**
 * One card, compact, as on a deck building site: the whole picture next to the name, cost, type
 * and figures over the card's art, then the text of the card and the places it has in the deck.
 */
@Composable
fun CardDetailsContent(
    state: UiState<CardDetails>,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
    prices: CardPricesState,
    onFindPrices: () -> Unit,
) {
    // The name of the card is the large title of the page, so the bar does not repeat it.
    ScreenScaffold(
        title = stringResource(R.string.card_details_title),
        onNavigateBack = onNavigateBack,
        isOverArt = true,
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state, modifier = modifier, onRetry = onRetry) { details ->
            val printing = details.entries.map { it.printing }.firstOrNull { !it.isUnknown }
                ?: details.printing
            val sourceUrls = rememberCardImageUrls(details.card.name, printing)
            // A card outside the deck: the combo database's picture is of that very card.
            val urls = listOfNotNull(details.comboImageUrl) + sourceUrls
            val scrollState = rememberScrollState()
            var bannerHeight by remember { mutableIntStateOf(0) }
            // What lies above the content: the system status bar and the top bar of the screen.
            val heightAbove = padding.calculateTopPadding()
            Box(modifier) {
                ArtBackdrop(urls.firstOrNull(), heightAbove, { bannerHeight }, { scrollState.value })
                Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
                    CardBanner(details, urls, Modifier.onSizeChanged { bannerHeight = it.height })
                    Column(
                        Modifier.padding(Spacing.m),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s),
                    ) {
                        CardRules(details, printing)
                        Rulings(details)
                        HorizontalDivider()
                        DeckPlaces(details)
                        MatchupUsage(details)
                        CardPricesBlock(prices, onFindPrices)
                        ScryfallLink(details.card.name, printing)
                    }
                }
            }
        }
    }
}

/** The facts of the card beside its picture, which is shown whole and untouched. */
@Composable
private fun CardBanner(details: CardDetails, urls: List<String>, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Spacing.m, end = Spacing.m, top = Spacing.m),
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
                .padding(top = Spacing.s),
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
                Text(
                    it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.colors.textPrimary,
                    modifier = Modifier.testTag(CardDetailsTestTags.TYPE_LINE),
                )
            }
            details.card.figures?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.colors.textPrimary,
                    modifier = Modifier.testTag(CardDetailsTestTags.POWER_TOUGHNESS),
                )
            }
        }
    }
}

/** Power and toughness as one line; `null` for a card that has none. */
private val Card.figures: String?
    get() = if (power != null && toughness != null) "$power / $toughness" else null

/** The rules text and the flavor text, in the order a card prints them. */
@Composable
private fun CardRules(details: CardDetails, printing: CardPrinting) {
    val card = details.card
    val tokens = MaterialTheme.tokens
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
    // Decks imported before the app kept the figures have none until they are updated.
    val hasFigures = card.typeLine?.let { type -> TYPES_WITH_FIGURES.any { it in type } } == true
    if (card.figures == null && hasFigures && details.entries.isNotEmpty()) {
        Text(
            stringResource(R.string.card_details_no_figures),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
            modifier = Modifier.testTag(CardDetailsTestTags.NO_FIGURES),
        )
    }
}

private val TYPES_WITH_FIGURES = listOf("Creature", "Vehicle")

/** The official rulings of a card of the deck. Without them the card says how to load them. */
@Composable
private fun Rulings(details: CardDetails) {
    // A card outside the deck is not in the library; one read from Scryfall has its rulings loaded.
    if (details.entries.isEmpty() && !details.isPreview) return
    val tokens = MaterialTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(stringResource(R.string.card_details_rulings), style = MaterialTheme.typography.titleSmall)
        if (details.rulings.isEmpty()) {
            Text(
                stringResource(
                    if (details.card.rulingsSyncedAt == null && !details.isPreview) {
                        R.string.card_details_rulings_not_loaded
                    } else {
                        R.string.card_details_rulings_none
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
                modifier = Modifier.testTag(CardDetailsTestTags.RULINGS_HINT),
            )
        }
        details.rulings.forEach { ruling ->
            Column(Modifier.testTag(CardDetailsTestTags.RULING)) {
                Text(ruling.publishedAt, style = MaterialTheme.typography.labelSmall, color = tokens.colors.textSecondary)
                ManaText(ruling.comment, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Where the deck has the card, and which printing: one line for each section. */
@Composable
private fun DeckPlaces(details: CardDetails) {
    if (details.isPreview) return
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

/**
 * The matchups of the deck that bring the card in from the sideboard, and how many copies. Shown
 * only for a card of the deck's sideboard.
 */
@Composable
private fun MatchupUsage(details: CardDetails) {
    val usage = details.sideboardUsage ?: return
    val tokens = MaterialTheme.tokens
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier.testTag(CardDetailsTestTags.MATCHUPS),
    ) {
        Text(stringResource(R.string.card_details_matchups), style = MaterialTheme.typography.titleSmall)
        if (!usage.isUsed) {
            Text(
                stringResource(R.string.sideboard_not_used_in_matchups),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
            return@Column
        }
        Text(
            stringResource(R.string.sideboard_used_in_matchups, usage.maxQuantity),
            style = MaterialTheme.typography.bodyMedium,
        )
        usage.matchups.forEach { use ->
            Text(
                stringResource(
                    R.string.card_details_matchup_line,
                    use.opponentName,
                    stringResource(PlayOrder.ON_THE_PLAY.labelRes()),
                    use.onThePlay,
                    stringResource(PlayOrder.ON_THE_DRAW.labelRes()),
                    use.onTheDraw,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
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
            prices = CardPricesState.Idle,
            onFindPrices = {},
        )
    }
}
