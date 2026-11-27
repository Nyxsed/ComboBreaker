package ru.nyxsed.combobreaker.feature.combos.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.ComboZone
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.ui.ColorIdentityIndicator
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.combos.comboTitle
import ru.nyxsed.combobreaker.feature.combos.explanationRes
import ru.nyxsed.combobreaker.feature.combos.labelRes
import ru.nyxsed.combobreaker.feature.combos.missingText

object ComboDetailsTestTags {
    const val CONTENT = "combo_details_content"
    const val OPEN_SOURCE = "combo_details_open_source"
    fun cardImage(cardName: String) = "combo_details_card_image_$cardName"
}

@Composable
fun ComboDetailsScreen(
    onNavigateBack: () -> Unit,
    onOpenCard: (deckId: Long, comboId: String, card: ComboCardEntry) -> Unit,
    viewModel: ComboDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ComboDetailsContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onRetry = viewModel::onRetry,
        onOpenCard = { entry ->
            (state as? UiState.Success)?.data?.let { onOpenCard(it.deckId, it.match.combo.id, entry) }
        },
    )
}

@Composable
fun ComboDetailsContent(
    state: UiState<ComboDetails>,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenCard: (ComboCardEntry) -> Unit = {},
) {
    ScreenScaffold(title = stringResource(R.string.combo_details_title), onNavigateBack = onNavigateBack) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state, modifier = modifier, onRetry = onRetry) { details ->
            Column(
                modifier
                    .verticalScroll(rememberScrollState())
                    .testTag(ComboDetailsTestTags.CONTENT),
            ) {
                Header(details.match)
                Cards(details, onOpenCard)
                Prerequisites(details.match.combo)
                Steps(details.match.combo.steps)
                TextList(R.string.combo_details_results, details.match.combo.results)
                if (details.match.combo.notes.isNotEmpty()) {
                    TextList(R.string.combo_details_notes, listOf(details.match.combo.notes))
                }
                SourceLink(details)
            }
        }
    }
}

@Composable
private fun Header(match: ComboMatch) {
    Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        // Names have no braces; a required "any card of a kind" may, e.g. {C}.
        ManaText(comboTitle(match.combo), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(match.category.labelRes()), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(match.category.explanationRes()), style = MaterialTheme.typography.bodyMedium)
        missingText(match.missing)?.let {
            ManaText(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        }
        if (!match.combo.isLegalInCommander) {
            Text(stringResource(R.string.combo_not_legal_in_commander), color = MaterialTheme.colorScheme.error)
        }
        if (match.combo.isSpoiler) Text(stringResource(R.string.combo_spoiler))
        Text(
            stringResource(R.string.combo_required_cards, match.combo.requiredCardCount),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (match.combo.colorIdentity.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(stringResource(R.string.combo_color_identity), style = MaterialTheme.typography.bodyMedium)
                // Letters of the database, e.g. "UB"; "C" means no color.
                ColorIdentityIndicator(
                    match.combo.colorIdentity.mapNotNull(MtgColor::fromSymbol).toSet(),
                    symbolSize = 20.sp,
                )
            }
        }
    }
}

@Composable
private fun Cards(details: ComboDetails, onOpenCard: (ComboCardEntry) -> Unit) {
    SectionHeader(stringResource(R.string.combo_details_cards))
    details.cards.forEach { entry ->
        val card = entry.card
        CardListItem(
            cardName = card.name,
            imageUrls = comboCardImageUrls(entry),
            headline = stringResource(R.string.deck_details_card_line, card.quantity, card.name),
            manaCost = entry.deckCard?.card?.manaCost,
            imageWidth = 56.dp,
            onImageClick = { onOpenCard(entry) },
            imageClickLabel = stringResource(R.string.card_finder_open_card),
            imageModifier = Modifier.testTag(ComboDetailsTestTags.cardImage(card.name)),
            supportingContent = pieceDetails(card.zones, card.stateNotes, card.mustBeCommander),
        )
    }
    details.match.combo.templates.forEach { template ->
        // "Any card of a kind" is not a particular card, so it has no picture.
        ListItem(
            headlineContent = {
                ManaText(
                    stringResource(
                        R.string.deck_details_card_line,
                        template.quantity,
                        stringResource(R.string.combo_template, template.name),
                    ),
                )
            },
            supportingContent = pieceDetails(template.zones, template.stateNotes, mustBeCommander = false),
        )
    }
}

/**
 * The deck's own printing first (the same, already cached picture as on the deck page), then the
 * combo database's picture. For a card outside the deck the order is the other way round.
 */
@Composable
private fun comboCardImageUrls(entry: ComboCardEntry): List<String> {
    val deckCard = entry.deckCard
    val sourceUrls = rememberCardImageUrls(
        deckCard?.card?.name ?: entry.card.name,
        deckCard?.printing ?: CardPrinting.Unknown,
    )
    val databaseUrls = listOfNotNull(entry.card.imageUrl)
    return if (deckCard != null) sourceUrls + databaseUrls else databaseUrls + sourceUrls
}

@Composable
private fun pieceDetails(zones: List<ComboZone>, notes: List<String>, mustBeCommander: Boolean): (@Composable () -> Unit)? {
    val details = buildList {
        if (zones.isNotEmpty()) {
            val names = zones.map { stringResource(it.labelRes()) }
            add(stringResource(R.string.combo_zones, names.joinToString(", ")))
        }
        addAll(notes)
        if (mustBeCommander) add(stringResource(R.string.combo_must_be_commander))
    }
    return if (details.isEmpty()) null else {
        { ManaText(details.joinToString("\n")) }
    }
}

/** Conditions required before the combo starts, as written by the database. */
@Composable
private fun Prerequisites(combo: Combo) {
    val rows = listOfNotNull(
        combo.manaNeeded.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.combo_mana_needed, it) },
        combo.easyPrerequisites.takeIf { it.isNotEmpty() },
        combo.notablePrerequisites.takeIf { it.isNotEmpty() },
    )
    if (rows.isNotEmpty()) TextList(R.string.combo_details_prerequisites, rows)
}

@Composable
private fun TextList(titleRes: Int, rows: List<String>) {
    if (rows.isEmpty()) return
    SectionHeader(stringResource(titleRes))
    SelectionContainer {
        Column(
            Modifier.padding(horizontal = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            rows.forEach { ManaText(it, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

/** The database writes one step per line. */
@Composable
private fun Steps(steps: String) {
    val lines = steps.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return
    SectionHeader(stringResource(R.string.combo_details_steps))
    SelectionContainer {
        Column(
            Modifier.padding(horizontal = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            lines.forEachIndexed { index, line ->
                Row {
                    Text("${index + 1}.", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(32.dp))
                    ManaText(line, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun SourceLink(details: ComboDetails) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        PrimaryButton(
            onClick = { uriHandler.openUri(details.match.combo.url) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(ComboDetailsTestTags.OPEN_SOURCE),
        ) {
            Text(stringResource(R.string.combo_open_in_source, details.providerName))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ComboDetailsPreview() {
    val combo = Combo(
        id = "1",
        cards = listOf(ComboCard("Demonic Consultation", zones = listOf(ComboZone.HAND))),
        results = listOf("Win the game"),
        steps = "Cast Demonic Consultation.\nWin.",
        manaNeeded = "{U}{U}{B}",
        url = "",
    )
    ComboBreakerTheme {
        ComboDetailsContent(
            UiState.Success(ComboDetails(ComboMatch(ComboCategory.INCLUDED, combo), "Commander Spellbook")),
            {},
            {},
        )
    }
}
