package ru.nyxsed.combobreaker.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.app.navigation.TopLevelDestination
import ru.nyxsed.combobreaker.core.designsystem.component.BadgeStyle
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.NoticeBanner
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedBottomNavigation
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedCheckbox
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedFilterChip
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedNavigationItem
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedRadioButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSwitch
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFaceCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.ui.ActiveDeckCard
import ru.nyxsed.combobreaker.core.ui.ColorIdentityIndicator
import ru.nyxsed.combobreaker.core.ui.DeckTile
import ru.nyxsed.combobreaker.core.ui.FormatBadge
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import java.time.Instant

object ThemePreviewTestTags {
    const val PREVIEW = "theme_preview"
}

/** The same made-up data for every theme, so that only the look differs. */
internal object ThemeSample {
    private val date: Instant = Instant.parse("2026-01-15T12:00:00Z")

    private fun deck(id: Long, name: String, face: String, active: Boolean) = DeckSummary(
        deck = Deck(
            id = id,
            name = name,
            format = DeckFormat.PAUPER,
            source = DeckSource(DeckSourceType.TEXT),
            isActive = active,
            createdAt = date,
            updatedAt = date,
        ),
        deckCardCount = 60,
        sideboardCardCount = 15,
        commanderNames = emptyList(),
        faceCards = listOf(DeckFaceCard(id, face)),
        colorIdentity = setOf(MtgColor.GREEN),
    )

    // Negative ids: they can never be a stored deck.
    val libraryDeck = deck(-2, "Elfball", "Elvish Mystic", active = false)
    val activeDeck = deck(-1, "Mono-Green Stompy", "Llanowar Elves", active = true)

    /** Quantity, name (the last one is deliberately long) and mana cost. */
    val cards = listOf(
        Triple(4, "Llanowar Elves", "{G}"),
        Triple(2, "Hydroblast", "{U}"),
        Triple(1, "Asmoranomardicadaistinaculdacar", "{1}{B/R}"),
    )
}

/**
 * How the current theme looks: the app's own components with sample data. Nothing here does
 * anything, apart from showing pressed and chosen states.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemePreview(modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.tokens
    var text by remember { mutableStateOf("Mono-Blue Faeries") }
    var segment by remember { mutableIntStateOf(0) }
    var isChecked by remember { mutableStateOf(true) }
    Surface(
        color = tokens.colors.background,
        contentColor = tokens.colors.textPrimary,
        modifier = modifier
            .fillMaxWidth()
            .testTag(ThemePreviewTestTags.PREVIEW),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SectionHeader(stringResource(R.string.deck_library_title))
            Column(
                Modifier.padding(horizontal = Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                DeckTile(ThemeSample.activeDeck, onClick = {})
                DeckTile(ThemeSample.libraryDeck, onClick = {})
                ActiveDeckCard(
                    ThemeSample.activeDeck,
                    onSwitchDeck = {},
                    switchTestTag = "theme_preview_switch",
                    onOpenDeck = {},
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    PrimaryButton(onClick = {}) { Text(stringResource(R.string.action_save)) }
                    SecondaryButton(onClick = {}) { Text(stringResource(R.string.action_edit)) }
                    TertiaryButton(onClick = {}) { Text(stringResource(R.string.action_cancel)) }
                    DestructiveButton(onClick = {}) { Text(stringResource(R.string.action_delete)) }
                    PrimaryButton(onClick = {}, enabled = false) { Text(stringResource(R.string.appearance_unavailable)) }
                }
                ThemedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.ai_opponent)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ThemedSegmentedControl(
                    options = listOf(0, 1),
                    selected = segment,
                    label = { stringResource(if (it == 0) R.string.import_mode_link else R.string.import_mode_text) },
                    onSelected = { segment = it },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThemedCheckbox(isChecked, { isChecked = it })
                    ThemedRadioButton(selected = true, onClick = null)
                    ThemedSwitch(isChecked, { isChecked = it }, Modifier.padding(start = Spacing.s))
                    ThemedFilterChip(
                        selected = isChecked,
                        onClick = { isChecked = !isChecked },
                        label = { Text(stringResource(R.string.deck_library_all_formats)) },
                        modifier = Modifier.padding(start = Spacing.s),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatBadge(DeckFormat.PAUPER)
                    StatusBadge(stringResource(R.string.deck_active))
                    StatusBadge(
                        stringResource(R.string.matchups_unbalanced),
                        style = BadgeStyle.WARNING,
                        icon = Icons.Filled.Warning,
                    )
                    ColorIdentityIndicator(MtgColor.entries.toSet())
                }
                NoticeBanner(stringResource(R.string.appearance_sample_error), isError = true)
            }
            SectionHeader(stringResource(R.string.deck_details_tab_cards))
            Column {
                ThemeSample.cards.forEach { (quantity, name, cost) ->
                    CardListItem(
                        cardName = name,
                        imageUrls = rememberCardImageUrls(name),
                        headline = stringResource(R.string.deck_details_card_line, quantity, name),
                        manaCost = cost,
                    )
                }
            }
            ManaText(
                stringResource(R.string.appearance_sample_advice),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = Spacing.m),
            )
            ThemedBottomNavigation(
                items = TopLevelDestination.entries.mapIndexed { index, destination ->
                    ThemedNavigationItem(
                        label = stringResource(destination.labelRes),
                        icon = destination.icon,
                        selected = index == 0,
                        onClick = {},
                    )
                },
                insets = WindowInsets(0),
            )
        }
    }
}
