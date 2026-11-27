package ru.nyxsed.combobreaker.feature.decks.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.MtgColor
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
}

@Composable
fun CardDetailsScreen(
    onNavigateBack: () -> Unit,
    viewModel: CardDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CardDetailsContent(state = state, onNavigateBack = onNavigateBack, onRetry = viewModel::onRetry)
}

@Composable
fun CardDetailsContent(
    state: UiState<CardDetails>,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
) {
    val title = (state as? UiState.Success)?.data?.card?.name ?: stringResource(R.string.card_details_title)
    ScreenScaffold(title = title, onNavigateBack = onNavigateBack) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state, modifier = modifier, onRetry = onRetry) { details ->
            Column(modifier.verticalScroll(rememberScrollState())) {
                CardPicture(details)
                if (details.entries.isEmpty()) {
                    Text(
                        stringResource(R.string.card_details_not_in_deck),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                    )
                } else {
                    SectionHeader(stringResource(R.string.card_details_in_deck))
                }
                details.entries.forEach { entry ->
                    ListItem(
                        headlineContent = {
                            Text(stringResource(R.string.card_details_quantity, stringResource(entry.board.labelRes()), entry.quantity))
                        },
                        supportingContent = printingLabel(entry.printing)?.let { { Text(it) } },
                    )
                }
                // A card outside the deck shows only what the combo database told about it: the
                // texts about missing import data would be wrong for it.
                val isDeckCard = details.entries.isNotEmpty()
                if (isDeckCard || details.card.typeLine != null) CardDataSection(details.card)
                if (isDeckCard || details.card.oracleId != null) IdentifiersSection(details)
            }
        }
    }
}

/** The large picture of the card, in the printing the deck lists. */
@Composable
private fun CardPicture(details: CardDetails) {
    val printing = details.entries.map { it.printing }.firstOrNull { !it.isUnknown } ?: CardPrinting.Unknown
    val sourceUrls = rememberCardImageUrls(details.card.name, printing)
    // A card outside the deck: the combo database's picture is of that very card.
    val urls = listOfNotNull(details.comboImageUrl) + sourceUrls
    Box(
        Modifier
            .fillMaxWidth()
            .padding(Spacing.m),
        contentAlignment = Alignment.Center,
    ) {
        CardImage(
            urls = urls,
            cardName = details.card.name,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .testTag(CardDetailsTestTags.IMAGE),
            allowRetry = true,
        )
    }
}

@Composable
private fun CardDataSection(card: Card) {
    SectionHeader(stringResource(R.string.card_details_data))
    val rows = listOfNotNull(
        card.manaCost?.takeIf { it.isNotBlank() }?.let { R.string.card_details_mana_cost to it },
        card.manaValue?.let { R.string.card_details_mana_value to formatManaValue(it) },
        card.typeLine?.let { R.string.card_details_type to it },
        card.oracleText?.let { R.string.card_details_text to it },
        card.colors.takeIf { it.isNotEmpty() }?.let { R.string.card_details_colors to it.symbols() },
        card.colorIdentity.takeIf { it.isNotEmpty() }?.let { R.string.card_details_color_identity to it.symbols() },
    )
    if (rows.isEmpty()) {
        Text(
            stringResource(R.string.card_details_no_data),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = Spacing.m),
        )
    }
    rows.forEach { (label, value) ->
        LabeledValue(stringResource(label)) {
            when (label) {
                // Costs and colors are rows of symbols; the rules text has them inside sentences.
                R.string.card_details_mana_cost,
                R.string.card_details_colors,
                R.string.card_details_color_identity,
                -> ManaCost(value, symbolSize = 22.sp)
                R.string.card_details_text -> ManaText(value)
                else -> Text(value)
            }
        }
    }
}

private fun formatManaValue(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

/** Colors in WUBRG order as mana symbols, e.g. `{U}{G}`. */
private fun Set<MtgColor>.symbols(): String =
    MtgColor.entries.filter { it in this }.joinToString("") { "{${it.symbol}}" }

@Composable
private fun PrintingsSection(printings: List<CardPrinting>) {
    val described = printings.filter { it.setName != null || it.rarity != null || it.finish != null }
    if (described.isEmpty()) return
    SectionHeader(stringResource(R.string.card_details_printings))
    described.forEach { printing ->
        ListItem(
            headlineContent = { Text(listOfNotNull(printing.setName, printingLabel(printing)).joinToString(" · ")) },
            supportingContent = {
                val parts = listOfNotNull(
                    printing.rarity?.let { rarity -> rarityLabelRes(rarity)?.let { stringResource(it) } ?: rarity },
                    printing.finish?.let { stringResource(it.labelRes()) },
                )
                if (parts.isNotEmpty()) Text(parts.joinToString(" · "))
            },
        )
    }
}

@Composable
private fun IdentifiersSection(details: CardDetails) {
    val printings = details.entries.map { it.printing }.filterNot(CardPrinting::isUnknown).distinct()
    PrintingsSection(printings)
    SectionHeader(stringResource(R.string.card_details_identifiers))
    val rows = buildList {
        details.card.oracleId?.let { add(R.string.card_details_oracle_id to it) }
        printings.forEach { printing ->
            printing.sourceCardId?.let { add(R.string.card_details_source_card_id to it) }
            printing.printingId?.let { add(R.string.card_details_printing_id to it) }
        }
    }
    // Set code and collector number are shown next to each section entry above.
    if (rows.isEmpty()) {
        Text(
            stringResource(R.string.card_details_no_identifiers),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = Spacing.m),
        )
    }
    rows.forEach { (label, value) -> LabeledValue(stringResource(label)) { Text(value) } }
}

@Composable
private fun LabeledValue(label: String, value: @Composable () -> Unit) {
    ListItem(
        overlineContent = { Text(label) },
        headlineContent = { SelectionContainer { value() } },
    )
}

@Preview(showBackground = true)
@Composable
private fun CardDetailsPreview() {
    val card = Card(1, "Lightning Bolt")
    ComboBreakerTheme {
        CardDetailsContent(
            state = UiState.Success(
                CardDetails(card, listOf(DeckCard(card, 4, DeckBoard.MAIN, CardPrinting(setCode = "2XM", collectorNumber = "129")))),
            ),
            onNavigateBack = {},
            onRetry = {},
        )
    }
}
