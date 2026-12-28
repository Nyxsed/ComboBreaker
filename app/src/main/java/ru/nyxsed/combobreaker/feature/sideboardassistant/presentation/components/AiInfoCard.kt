package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.InfoCard
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedFilterChip
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.diff.CardChange
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.diff.DiffKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.diff.MatchupVersionDiff
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.diff.MatchupVersionDiffCalculator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.SourceList
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.GenerationLine

object AiInfoTestTags {
    const val CARD = "ai_info_card"
    const val TOGGLE = "ai_info_toggle"
    const val OUTDATED = "ai_info_outdated"
    const val VERSIONS = "ai_info_versions"
    const val DIFF = "ai_info_diff"
    const val RESTORE = "ai_info_restore"
    fun version(versionId: Long) = "ai_info_version_$versionId"
}

/**
 * How a matchup was produced, shown in the matchup editor. The explanations are those of the
 * selected recommendation; the plan may have been edited since. Older generations stay available
 * and are compared with the one before them.
 */
@Composable
fun AiInfoCard(
    info: MatchupAiInfo,
    versions: List<MatchupAiVersion> = emptyList(),
    isOutdated: Boolean = false,
    isDirty: Boolean = false,
    onRestoreVersion: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val saved = remember(versions) { versions.filter { it.info?.pending == null } }
    val selected = saved.firstOrNull { it.id == selectedId }
        ?: saved.firstOrNull { it.isActive }
        ?: saved.firstOrNull()
    // A new generation replaces the selected one; fall back to the active version.
    LaunchedEffect(saved.map { it.id }, selectedId) {
        if (selectedId != null && saved.none { it.id == selectedId }) selectedId = null
    }
    val chosen = if (selected != null) selected.info else info
    val index = selected?.let { current -> saved.indexOfFirst { it.id == current.id } } ?: -1
    val previous = if (index >= 0) saved.getOrNull(index + 1) else null
    val diff = if (selected != null && previous != null) {
        remember(previous.id, selected.id) { MatchupVersionDiffCalculator.compare(previous, selected) }
    } else {
        null
    }
    val context = LocalContext.current

    InfoCard(
        modifier
            .fillMaxWidth()
            .testTag(AiInfoTestTags.CARD),
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.ai_info_title), style = MaterialTheme.typography.titleSmall)
            if (isOutdated && selected?.isActive != false && chosen != null) {
                Notice(stringResource(R.string.ai_info_outdated), Modifier.testTag(AiInfoTestTags.OUTDATED))
            }
            if (saved.size > 1) {
                SectionHeader(stringResource(R.string.ai_versions))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    modifier = Modifier.testTag(AiInfoTestTags.VERSIONS),
                ) {
                    saved.forEach { version ->
                        ThemedFilterChip(
                            selected = version.id == (selected?.id ?: -1),
                            onClick = { selectedId = version.id },
                            label = {
                                Text(
                                    versionLabel(
                                        version,
                                        context = context,
                                        current = version.isActive,
                                    ),
                                )
                            },
                            modifier = Modifier.testTag(AiInfoTestTags.version(version.id)),
                        )
                    }
                }
            }
            if (chosen != null) {
                GenerationLine(chosen.generation)
            } else {
                Text(stringResource(R.string.ai_version_manual_plan), style = MaterialTheme.typography.bodySmall)
            }
            if (selected != null && !selected.isActive && chosen != null) {
                TertiaryButton(
                    onClick = { onRestoreVersion(selected.id) },
                    enabled = selected.plan != null && !isDirty,
                    modifier = Modifier.testTag(AiInfoTestTags.RESTORE),
                ) {
                    Text(stringResource(R.string.ai_version_make_current))
                }
            }
            if (chosen != null) {
                TertiaryButton(onClick = { isExpanded = !isExpanded }, modifier = Modifier.testTag(AiInfoTestTags.TOGGLE)) {
                    Text(stringResource(if (isExpanded) R.string.ai_info_hide else R.string.ai_info_show))
                }
            }
            if (isExpanded && chosen != null) {
                val byOrder = chosen.explanations.groupBy { it.playOrder }
                byOrder.forEach { (order, changes) ->
                    // Older plans had no play order: they are shown without a heading.
                    if (byOrder.size > 1) {
                        Text(stringResource(order.labelRes()), style = MaterialTheme.typography.titleMedium)
                    }
                    changes.forEach { change ->
                        val direction = if (change.isIn) "IN" else "OUT"
                        Text(
                            "$direction ${change.quantity} × ${change.cardName}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        ManaText(change.reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                BulletSection(stringResource(R.string.ai_assumptions), chosen.assumptions)
                BulletSection(stringResource(R.string.ai_model_warnings), chosen.warnings)
                if (chosen.sources.isNotEmpty()) SourceList(chosen.sources, chosen.sourceOrigin)
            }
            if (diff != null) {
                SectionHeader(stringResource(R.string.ai_diff_title))
                VersionDiff(diff, Modifier.testTag(AiInfoTestTags.DIFF))
            }
        }
    }
}

@Composable
private fun versionLabel(
    version: MatchupAiVersion,
    context: android.content.Context,
    current: Boolean,
): String {
    val generation = version.info?.generation
    val date = generation?.let {
        DateUtils.formatDateTime(
            context,
            it.generatedAtMillis,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
        )
    }
    val how = if (generation == null) {
        stringResource(R.string.ai_version_manual)
    } else if (generation.interaction == AIInteractionMode.MANUAL) {
        stringResource(R.string.ai_version_manual)
    } else {
        generation.model?.takeIf { it.isNotBlank() } ?: generation.provider?.displayName().orEmpty()
    }
    val label = listOfNotNull(date, how).filter { it.isNotBlank() }.joinToString(" · ")
    return if (current) stringResource(R.string.ai_version_current_label, label) else label
}

@Composable
private fun VersionDiff(diff: MatchupVersionDiff, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (!diff.isPlanCompared && diff.assumptionsAdded.isEmpty() && diff.assumptionsRemoved.isEmpty() &&
            diff.warningsAdded.isEmpty() && diff.warningsRemoved.isEmpty()
        ) {
            Text(stringResource(R.string.ai_diff_plan_missing), style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        if (!diff.isPlanCompared) {
            Text(stringResource(R.string.ai_diff_plan_missing), style = MaterialTheme.typography.bodySmall)
        }
        if (!diff.hasChanges && diff.isPlanCompared) {
            Text(stringResource(R.string.ai_diff_identical), style = MaterialTheme.typography.bodySmall)
        }
        diff.cardChanges.groupBy { it.playOrder }.forEach { (order, changes) ->
            Text(stringResource(order.labelRes()), style = MaterialTheme.typography.titleSmall)
            changes.groupBy { it.action }.forEach { (action, actionChanges) ->
                Text(
                    stringResource(
                        if (action == SideboardAction.IN) R.string.matchup_editor_in_title else R.string.matchup_editor_out_title,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                actionChanges.forEach { change ->
                    Text(cardChangeText(change), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        diff.adviceChanges.forEach { change ->
            Text(
                "${stringResource(change.playOrder.labelRes())}: ${stringResource(R.string.ai_diff_advice_changed)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (change.before.isNotBlank()) {
                ManaText(
                    "${stringResource(R.string.ai_diff_before)} ${change.before}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (change.after.isNotBlank()) {
                ManaText(
                    "${stringResource(R.string.ai_diff_after)} ${change.after}",
                    style = MaterialTheme.typography.bodySmall,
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
private fun cardChangeText(change: CardChange): String = when (change.kind) {
    DiffKind.ADDED -> stringResource(R.string.ai_diff_card_added, change.after, change.cardName)
    DiffKind.REMOVED -> stringResource(R.string.ai_diff_card_removed, change.before, change.cardName)
    DiffKind.QUANTITY_CHANGED -> stringResource(R.string.ai_diff_card_changed, change.before, change.after, change.cardName)
}
