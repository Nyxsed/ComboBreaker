package ru.nyxsed.combobreaker.feature.deckcoach.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachCardChange
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachChangeKind
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachReportDiff
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachSuggestionChange
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachTextSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.BulletSection

object CoachDiffTestTags {
    const val CARD = "coach_diff"
}

/** What changed in an analysis since the previous saved version. */
@Composable
fun CoachDiffCard(diff: CoachReportDiff, modifier: Modifier = Modifier) {
    Column(
        modifier
            .testTag(CoachDiffTestTags.CARD)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        SectionHeader(stringResource(R.string.coach_diff_title))
        if (!diff.hasChanges) {
            Text(
                stringResource(R.string.coach_diff_identical),
                style = MaterialTheme.typography.bodySmall,
            )
            return@Column
        }
        if (diff.mainboard.isNotEmpty()) {
            DiffHeader(stringResource(R.string.coach_main_suggestions))
            diff.mainboard.forEach { SuggestionLine(it) }
        }
        if (diff.openSideboard.hasChanges) {
            DiffHeader(stringResource(R.string.coach_sideboard_open))
            SideboardLines(diff.openSideboard.overviewChanged, diff.openSideboard.cards)
        }
        if (diff.localSideboard.hasChanges) {
            DiffHeader(stringResource(R.string.coach_sideboard_local))
            SideboardLines(diff.localSideboard.overviewChanged, diff.localSideboard.cards)
        }
        if (diff.keyCards.isNotEmpty()) {
            DiffHeader(stringResource(R.string.coach_key_cards))
            diff.keyCards.forEach { change ->
                val text = when (change.change) {
                    CoachChangeKind.ADDED -> stringResource(R.string.coach_diff_line_added, change.cardName)
                    CoachChangeKind.REMOVED -> stringResource(R.string.coach_diff_line_removed, change.cardName)
                    CoachChangeKind.CHANGED -> stringResource(R.string.coach_diff_line_changed, change.cardName)
                }
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (diff.mulliganChanged) {
            Text(stringResource(R.string.coach_diff_mulligan_changed), style = MaterialTheme.typography.bodyMedium)
        }
        if (diff.changedSections.isNotEmpty()) {
            DiffHeader(stringResource(R.string.coach_diff_changed_sections))
            diff.changedSections.forEach { section ->
                Text(
                    stringResource(R.string.coach_diff_section_line, stringResource(section.labelRes())),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        BulletSection(stringResource(R.string.ai_diff_assumptions_added), diff.assumptionsAdded)
        BulletSection(stringResource(R.string.ai_diff_assumptions_removed), diff.assumptionsRemoved)
        BulletSection(stringResource(R.string.ai_diff_warnings_added), diff.warningsAdded)
        BulletSection(stringResource(R.string.ai_diff_warnings_removed), diff.warningsRemoved)
    }
}

@Composable
private fun DiffHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SuggestionLine(change: CoachSuggestionChange) {
    val kind = stringResource(change.suggestionKind.labelRes())
    val text = when (change.change) {
        CoachChangeKind.ADDED -> stringResource(R.string.coach_diff_suggestion_added, kind, change.cardName)
        CoachChangeKind.REMOVED -> stringResource(R.string.coach_diff_suggestion_removed, kind, change.cardName)
        CoachChangeKind.CHANGED -> stringResource(
            R.string.coach_diff_suggestion_changed,
            kind,
            change.cardName,
            change.beforeQuantity?.toString().orEmpty(),
            change.afterQuantity?.toString().orEmpty(),
        )
    }
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SideboardLines(overviewChanged: Boolean, cards: List<CoachCardChange>) {
    if (overviewChanged) {
        Text(stringResource(R.string.coach_diff_overview_changed), style = MaterialTheme.typography.bodyMedium)
    }
    cards.forEach { change ->
        val text = when (change.change) {
            CoachChangeKind.ADDED -> stringResource(R.string.ai_diff_card_added, change.after, change.cardName)
            CoachChangeKind.REMOVED -> stringResource(R.string.ai_diff_card_removed, change.before, change.cardName)
            CoachChangeKind.CHANGED ->
                stringResource(R.string.ai_diff_card_changed, change.before, change.after, change.cardName)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun CoachTextSection.labelRes(): Int = when (this) {
    CoachTextSection.ARCHETYPE -> R.string.coach_diff_archetype
    CoachTextSection.SUMMARY -> R.string.coach_summary
    CoachTextSection.GAME_PLAN -> R.string.coach_game_plan
    CoachTextSection.STAGES -> R.string.coach_diff_stages
    CoachTextSection.WIN_CONDITIONS -> R.string.coach_win_conditions
    CoachTextSection.HAND_GUIDELINES -> R.string.coach_opening_hands
    CoachTextSection.GOOD_HANDS -> R.string.coach_good_hands
    CoachTextSection.BAD_HANDS -> R.string.coach_bad_hands
    CoachTextSection.NOTES -> R.string.coach_ai_notes
    CoachTextSection.SOURCES -> R.string.coach_diff_sources
}
