package ru.nyxsed.combobreaker.feature.deckcoach.presentation.components

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.BadgeStyle
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.AlternativeCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.AlternativeSideboard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardMention
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardSuggestion
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardSwap
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ExternalCheck
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestedCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.BulletSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.SourceList
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.displayName

object CoachReportTestTags {
    const val SUMMARY = "coach_summary"
    const val GAME_PLAN = "coach_game_plan"
    const val MULLIGAN = "coach_mulligan"
    const val AI_NOTES = "coach_ai_notes"
    const val GENERATION = "coach_generation"
    const val ALTERNATIVE_SIDEBOARD = "coach_alternative_sideboard"
    fun goodHand(index: Int) = "coach_good_hand_$index"
    fun badHand(index: Int) = "coach_bad_hand_$index"
    fun suggestion(name: String) = "coach_suggestion_$name"
}

/**
 * The pictures and mana costs of the cards of an analysis, taken from the deck as it is now. A
 * card the deck no longer has is still shown, by its name.
 *
 * @param onCardClick opens a card of the deck; `null` where there is nothing to open.
 */
class CoachCards(snapshot: DeckSnapshot?, val onCardClick: ((cardId: Long) -> Unit)? = null) {
    private val cards = snapshot?.cards.orEmpty()

    fun find(mention: CardMention): SnapshotCard? =
        cards.firstOrNull { it.cardId == mention.cardId && it.section == mention.section }
            ?: cards.firstOrNull { it.name == mention.name }
}

/**
 * One analysis, section by section. Everything here was written by the AI and checked by the app;
 * the player's own notes are shown elsewhere.
 */
fun LazyListScope.coachReport(report: DeckCoachReport, cards: CoachCards) {
    item(key = "coach_summary") {
        Column(Modifier.testTag(CoachReportTestTags.SUMMARY)) {
            SectionHeader(stringResource(R.string.coach_summary))
            Body(report.summary)
            val archetype = report.archetype
            if (archetype.name.isNotBlank()) {
                StatusBadge(
                    stringResource(
                        if (archetype.isCertain) R.string.coach_archetype else R.string.coach_archetype_uncertain,
                        archetype.name,
                    ),
                    style = if (archetype.isCertain) BadgeStyle.NEUTRAL else BadgeStyle.WARNING,
                    modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
                )
            }
        }
    }
    item(key = "coach_game_plan") {
        Column(Modifier.testTag(CoachReportTestTags.GAME_PLAN)) {
            SectionHeader(stringResource(R.string.coach_game_plan))
            Body(report.gamePlan)
            report.stages.forEach { stage -> Labelled(stage.title, stage.text) }
        }
    }
    if (report.winConditions.isNotEmpty()) {
        item(key = "coach_win_header") { SectionHeader(stringResource(R.string.coach_win_conditions)) }
        report.winConditions.forEachIndexed { index, condition ->
            item(key = "coach_win_$index") {
                Panel {
                    Text(condition.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.inPanel())
                    ManaText(condition.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.inPanel())
                    condition.cards.forEach { MentionRow(it, cards, headline = it.name) }
                }
            }
        }
    }
    if (report.keyCards.isNotEmpty()) {
        item(key = "coach_key_header") { SectionHeader(stringResource(R.string.coach_key_cards)) }
        report.keyCards.forEachIndexed { index, key ->
            item(key = "coach_key_$index") {
                Panel {
                    MentionRow(
                        key.card,
                        cards,
                        headline = stringResource(R.string.deck_details_card_line, key.copies, key.card.name),
                    )
                    Labelled(stringResource(R.string.coach_key_role), key.role)
                    Labelled(stringResource(R.string.coach_key_importance), key.importance)
                    Labelled(stringResource(R.string.coach_key_usage), key.usage)
                }
            }
        }
    }
    item(key = "coach_hand_guidelines") {
        Column {
            SectionHeader(stringResource(R.string.coach_opening_hands))
            if (report.handGuidelines.landCount.isNotBlank()) {
                Labelled(stringResource(R.string.coach_land_count), report.handGuidelines.landCount)
            }
            report.handGuidelines.principles.forEach { Bullet(it) }
        }
    }
    if (report.goodHands.isNotEmpty()) {
        item(key = "coach_good_header") { SectionHeader(stringResource(R.string.coach_good_hands)) }
        report.goodHands.forEachIndexed { index, hand ->
            item(key = "coach_good_$index") {
                Panel(Modifier.testTag(CoachReportTestTags.goodHand(index))) {
                    Hand(hand.cards, cards)
                    ManaText(hand.explanation, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.inPanel())
                    Labelled(stringResource(R.string.coach_first_turns), hand.firstTurns)
                    Labelled(stringResource(R.string.coach_why_keep), hand.keepReason)
                }
            }
        }
    }
    if (report.badHands.isNotEmpty()) {
        item(key = "coach_bad_header") { SectionHeader(stringResource(R.string.coach_bad_hands)) }
        report.badHands.forEachIndexed { index, hand ->
            item(key = "coach_bad_$index") {
                Panel(Modifier.testTag(CoachReportTestTags.badHand(index))) {
                    Hand(hand.cards, cards)
                    Labelled(stringResource(R.string.coach_problem), hand.problem)
                    if (hand.keepIf.isNotBlank()) Labelled(stringResource(R.string.coach_keep_if), hand.keepIf)
                }
            }
        }
    }
    item(key = "coach_mulligan") {
        Column(Modifier.testTag(CoachReportTestTags.MULLIGAN)) {
            SectionHeader(stringResource(R.string.coach_mulligan))
            Hint(stringResource(R.string.coach_mulligan_hint))
            LabelledList(stringResource(R.string.coach_mulligan_keep), report.mulligan.keep)
            LabelledList(stringResource(R.string.coach_mulligan_throw), report.mulligan.mulligan)
            LabelledList(stringResource(R.string.coach_mulligan_risky), report.mulligan.riskyKeeps)
            if (report.mulligan.valuableCards.isNotEmpty()) {
                Label(stringResource(R.string.coach_mulligan_valuable))
                report.mulligan.valuableCards.forEach { MentionRow(it, cards, headline = it.name) }
            }
        }
    }
    suggestions("main", R.string.coach_main_suggestions, report.mainboardSuggestions, cards)
    suggestions("side", R.string.coach_side_suggestions, report.sideboardSuggestions, cards)
    if (report.swaps.isNotEmpty()) {
        item(key = "coach_swaps_header") {
            Column {
                SectionHeader(stringResource(R.string.coach_swaps))
                Hint(stringResource(R.string.coach_suggestions_hint))
            }
        }
        report.swaps.forEachIndexed { index, swap ->
            item(key = "coach_swap_$index") { SwapPanel(swap, cards) }
        }
    }
    report.alternativeSideboard?.let { alternativeSideboard(it, report.generation.usedLocalMeta, cards) }
    if (report.notes.isNotEmpty()) {
        item(key = "coach_ai_notes") {
            Column(Modifier.testTag(CoachReportTestTags.AI_NOTES)) {
                BulletSection(stringResource(R.string.coach_ai_notes), report.notes)
            }
        }
    }
    item(key = "coach_assumptions") {
        Column {
            BulletSection(stringResource(R.string.coach_assumptions), report.assumptions)
            BulletSection(stringResource(R.string.coach_ai_warnings), report.warnings)
        }
    }
    item(key = "coach_sources") {
        Column {
            SectionHeader(stringResource(R.string.ai_sources))
            SourceList(report.sources, report.sourceOrigin, Modifier.padding(horizontal = Spacing.m))
        }
    }
    item(key = "coach_generation") { GenerationInfo(report) }
}

/** @param isForLocalMeta the request carried the local metagame; otherwise an open one was meant. */
private fun LazyListScope.alternativeSideboard(
    sideboard: AlternativeSideboard,
    isForLocalMeta: Boolean,
    cards: CoachCards,
) {
    item(key = "coach_alternative_header") {
        Column(Modifier.testTag(CoachReportTestTags.ALTERNATIVE_SIDEBOARD)) {
            SectionHeader(stringResource(R.string.coach_alternative_sideboard))
            StatusBadge(
                stringResource(
                    if (isForLocalMeta) R.string.coach_alternative_local else R.string.coach_alternative_open,
                ),
                style = BadgeStyle.NEUTRAL,
                modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
            )
            Hint(stringResource(R.string.coach_alternative_hint))
            Hint(stringResource(R.string.coach_alternative_count, sideboard.cardCount, sideboard.size))
            if (sideboard.overview.isNotBlank()) Body(sideboard.overview)
        }
    }
    sideboard.cards.forEachIndexed { index, entry ->
        item(key = "coach_alternative_$index") { AlternativePanel(entry, cards) }
    }
}

@Composable
private fun AlternativePanel(entry: AlternativeCard, cards: CoachCards) {
    Panel {
        val copies = stringResource(R.string.coach_alternative_copies, entry.quantity)
        val now = if (entry.copiesInSideboard == 0) {
            stringResource(R.string.coach_alternative_new)
        } else {
            stringResource(R.string.coach_alternative_current, entry.copiesInSideboard)
        }
        StatusBadge("$copies · $now", style = BadgeStyle.NEUTRAL, modifier = Modifier.inPanel())
        SuggestedCardRow(entry.card, cards)
        ManaText(entry.reason, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.inPanel())
    }
}

private fun LazyListScope.suggestions(
    key: String,
    title: Int,
    suggestions: List<CardSuggestion>,
    cards: CoachCards,
) {
    if (suggestions.isEmpty()) return
    item(key = "coach_${key}_header") {
        Column {
            SectionHeader(stringResource(title))
            Hint(stringResource(R.string.coach_suggestions_hint))
        }
    }
    suggestions.forEachIndexed { index, suggestion ->
        item(key = "coach_${key}_$index") { SuggestionPanel(suggestion, cards) }
    }
}

@Composable
private fun SuggestionPanel(suggestion: CardSuggestion, cards: CoachCards) {
    Panel(Modifier.testTag(CoachReportTestTags.suggestion(suggestion.card?.name.orEmpty()))) {
        val kind = stringResource(suggestion.kind.labelRes())
        StatusBadge(
            suggestion.quantity?.let { stringResource(R.string.coach_kind_with_quantity, kind, it) } ?: kind,
            style = BadgeStyle.NEUTRAL,
            modifier = Modifier.inPanel(),
        )
        suggestion.card?.let { SuggestedCardRow(it, cards) }
        ManaText(suggestion.reason, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.inPanel())
        if (suggestion.tradeoffs.isNotBlank()) {
            Labelled(stringResource(R.string.coach_tradeoffs), suggestion.tradeoffs)
        }
    }
}

@Composable
private fun SwapPanel(swap: CardSwap, cards: CoachCards) {
    Panel {
        Label(stringResource(R.string.coach_swap_remove, swap.quantity))
        SuggestedCardRow(swap.remove, cards)
        Label(stringResource(R.string.coach_swap_add, swap.quantity))
        SuggestedCardRow(swap.add, cards)
        ManaText(swap.reason, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.inPanel())
        Labelled(stringResource(R.string.coach_swap_benefit), swap.benefit)
        Labelled(stringResource(R.string.coach_swap_drawbacks), swap.drawbacks)
    }
}

/** A card of the deck, or one from outside it with what is known about it. */
@Composable
private fun SuggestedCardRow(card: SuggestedCard, cards: CoachCards) {
    val inDeck = card.inDeck
    if (inDeck != null) {
        MentionRow(inDeck, cards, headline = inDeck.name)
        return
    }
    val external = card.external ?: return
    val isVerified = external.check == ExternalCheck.VERIFIED
    // A picture is asked for only for a card that is known to exist.
    CardListItem(
        cardName = external.name,
        imageUrls = if (isVerified) rememberCardImageUrls(external.name, CardPrinting.Unknown) else emptyList(),
        headline = external.name,
        supportingContent = { Text(external.typeLine ?: stringResource(R.string.coach_not_in_deck)) },
    )
    StatusBadge(
        stringResource(if (isVerified) R.string.coach_external_verified else R.string.coach_external_unverified),
        style = if (isVerified) BadgeStyle.NEUTRAL else BadgeStyle.WARNING,
        modifier = Modifier.inPanel(),
    )
    external.pageUrl?.let { url ->
        val uriHandler = LocalUriHandler.current
        TertiaryButton(onClick = { runCatching { uriHandler.openUri(url) } }) {
            Text(stringResource(R.string.coach_open_scryfall))
        }
    }
}

@Composable
private fun MentionRow(mention: CardMention, cards: CoachCards, headline: String) {
    val current = cards.find(mention)
    val onClick = cards.onCardClick
    CardListItem(
        cardName = mention.name,
        imageUrls = rememberCardImageUrls(mention.name, current?.printing ?: CardPrinting.Unknown),
        headline = headline,
        manaCost = current?.manaCost,
        modifier = if (current != null && onClick != null) {
            Modifier.clickable { onClick(current.cardId) }
        } else {
            Modifier
        },
    )
}

/** Seven cards as pictures, which can be enlarged, and as names for reading. */
@Composable
private fun Hand(hand: List<CardMention>, cards: CoachCards) {
    FlowRow(
        Modifier.inPanel(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        hand.forEach { mention ->
            CardImage(
                urls = rememberCardImageUrls(mention.name, cards.find(mention)?.printing ?: CardPrinting.Unknown),
                cardName = mention.name,
                modifier = Modifier.width(HandCardWidth),
                compact = true,
                enlargeOnClick = true,
            )
        }
    }
    val lines = hand.groupingBy { it.name }.eachCount()
        .map { (name, count) -> stringResource(R.string.deck_details_card_line, count, name) }
    Text(
        lines.joinToString(", "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.inPanel(),
    )
}

private val HandCardWidth = 72.dp

@Composable
private fun GenerationInfo(report: DeckCoachReport) {
    val generation = report.generation
    val context = LocalContext.current
    Column(Modifier.testTag(CoachReportTestTags.GENERATION)) {
        SectionHeader(stringResource(R.string.coach_generation))
        val created = DateUtils.formatDateTime(
            context,
            generation.createdAtMillis,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR,
        )
        val asked = if (generation.interaction == AIInteractionMode.MANUAL) {
            stringResource(R.string.coach_generation_manual)
        } else {
            stringResource(
                R.string.coach_generation_api,
                generation.provider?.displayName().orEmpty(),
                generation.model.orEmpty(),
            )
        }
        val knowledge = stringResource(
            when {
                generation.usedWebResearch -> R.string.coach_generation_web_used
                generation.knowledgeMode == KnowledgeMode.WEB_RESEARCH -> R.string.ai_web_asked
                else -> R.string.ai_knowledge_model
            },
        )
        listOf(
            asked,
            created,
            knowledge,
            stringResource(
                if (generation.usedUserNotes) R.string.coach_generation_notes_used else R.string.coach_generation_notes_not_used,
            ),
            // General analyses do not read game observations: there are none yet to read.
            stringResource(R.string.coach_generation_versions, generation.promptVersion, generation.deckFingerprint.take(8)),
        ).forEach { Hint(it) }
    }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ContentCard(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
    ) {
        Column(
            Modifier.padding(vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            content = content,
        )
    }
}

private fun Modifier.inPanel() = padding(horizontal = Spacing.m)

@Composable
private fun Body(text: String) {
    ManaText(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Spacing.m))
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.m),
    )
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = Spacing.m),
    )
}

@Composable
private fun Labelled(label: String, text: String) {
    if (text.isBlank()) return
    Column(Modifier.padding(top = Spacing.xs)) {
        if (label.isNotBlank()) Label(label)
        Body(text)
    }
}

@Composable
private fun Bullet(text: String) = Body("• $text")

@Composable
private fun LabelledList(label: String, lines: List<String>) {
    if (lines.isEmpty()) return
    Column(Modifier.padding(top = Spacing.xs)) {
        Label(label)
        lines.forEach { Bullet(it) }
    }
}
