package ru.nyxsed.combobreaker.feature.matchups.list

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.component.BadgeStyle
import ru.nyxsed.combobreaker.core.designsystem.component.SparklesIcon
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PendingPlan
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedCheckbox
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupOverview
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardSummary
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.playOrderCounts

object MatchupListTestTags {
    const val ADD = "matchups_add"
    const val SEARCH = "matchups_search"
    const val SELECTED = "matchups_selected"
    const val BULK_UPDATE = "matchups_bulk_update"
    const val SUMMARY = "matchups_sideboard_summary"
    const val ADVICE = "matchups_sideboard_advice"
    fun item(matchupId: Long) = "matchup_item_$matchupId"
    fun aiBadge(matchupId: Long) = "matchup_ai_$matchupId"
    fun brokenBadge(matchupId: Long) = "matchup_broken_$matchupId"
    fun copyBadge(matchupId: Long) = "matchup_copy_$matchupId"
    fun menu(matchupId: Long) = "matchup_menu_$matchupId"
}

/** What the list says about a matchup of the AI assistant. */
sealed interface AiMatchupMark {
    /**
     * Its plan was made by an AI.
     *
     * @param isOutdated the deck changed since.
     * @param isCopy it was saved beside another matchup of the same opponent.
     */
    data class Generated(val isOutdated: Boolean = false, val isCopy: Boolean = false) : AiMatchupMark

    /** Made without a plan, which can be generated later. */
    data class Empty(val reason: PendingPlan) : AiMatchupMark
}

data class MatchupListActions(
    val onQueryChange: (String) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onOpen: (matchupId: Long) -> Unit = {},
    val onCopy: (MatchupOverview) -> Unit = {},
    val onDelete: (MatchupOverview) -> Unit = {},
    /** Chooses or unchooses a matchup; a long press starts the choice. */
    val onToggleSelect: (matchupId: Long) -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onClearSelection: () -> Unit = {},
    /** Asks the AI for new plans of the chosen matchups with the same rules. */
    val onBulkUpdate: () -> Unit = {},
    /** Opens the AI advice for replacements of unused or rarely used sideboard cards. */
    val onSideboardAdvice: (() -> Unit)? = null,
)

/** The one gap between the controls above the matchup list. */
val MatchupControlGap = 12.dp

/** At least the touch size, so a button takes no invisible space of its own around it. */
val MatchupControlHeight = 48.dp

/**
 * Matchups section of a deck page.
 *
 * @param matchups matchups matching [query].
 * @param totalCount all matchups of the deck, to tell "no matchups" from "nothing found".
 */
fun LazyListScope.matchupList(
    matchups: List<MatchupOverview>,
    totalCount: Int,
    query: String,
    actions: MatchupListActions,
    /** The marks of the matchups of the AI assistant, by matchup id. */
    aiMatchups: Map<Long, AiMatchupMark> = emptyMap(),
    /** The matchups chosen for a common update; while any is chosen, a tap chooses instead of opening. */
    selected: Set<Long> = emptySet(),
    /** Usage summary of the deck's sideboard across all matchups; hidden by the caller when not useful. */
    summary: SideboardSummary? = null,
) {
    if (selected.isNotEmpty()) {
        item(key = "matchup_selection") {
            SelectionBar(selected.size, matchups.size, actions)
        }
    }
    item(key = "matchup_toolbar") {
        Column(
            Modifier.padding(horizontal = Spacing.m, vertical = MatchupControlGap),
            verticalArrangement = Arrangement.spacedBy(MatchupControlGap),
        ) {
            SecondaryButton(
                onClick = actions.onAdd,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MatchupControlHeight)
                    .testTag(MatchupListTestTags.ADD),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(Spacing.s))
                Text(stringResource(R.string.matchups_add))
            }
            if (totalCount > 0) {
                ThemedTextField(
                    value = query,
                    onValueChange = actions.onQueryChange,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.matchups_search)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            ThemedIconButton(onClick = { actions.onQueryChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MatchupListTestTags.SEARCH),
                )
            }
        }
    }
    if (summary != null) {
        item(key = "matchup_summary") {
            SideboardSummaryCard(
                summary = summary,
                onAdvice = actions.onSideboardAdvice,
                modifier = Modifier
                    .padding(horizontal = Spacing.m)
                    .padding(bottom = MatchupControlGap),
            )
        }
    }
    if (matchups.isEmpty()) {
        item(key = "matchup_empty") {
            Text(
                stringResource(if (totalCount == 0) R.string.matchups_empty else R.string.matchups_nothing_found),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(Spacing.m),
            )
        }
    }
    items(matchups, key = { "matchup_${it.id}" }) { overview ->
        MatchupListItem(overview, actions, aiMatchups[overview.id], selected.isNotEmpty(), overview.id in selected)
        HorizontalDivider()
    }
}

@Composable
private fun MatchupListItem(
    overview: MatchupOverview,
    actions: MatchupListActions,
    mark: AiMatchupMark?,
    isSelecting: Boolean,
    isSelected: Boolean,
) {
    val matchup = overview.plan.matchup
    ListItem(
        modifier = Modifier
            .combinedClickable(
                onClick = { if (isSelecting) actions.onToggleSelect(overview.id) else actions.onOpen(overview.id) },
                onLongClick = { actions.onToggleSelect(overview.id) },
            )
            .testTag(MatchupListTestTags.item(overview.id)),
        leadingContent = if (isSelecting) {
            { ThemedCheckbox(checked = isSelected, onCheckedChange = null) }
        } else {
            null
        },
        headlineContent = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(matchup.opponentName)
                if (overview.needsReview) {
                    // The deck changed and no longer has the cards of the plan.
                    StatusBadge(
                        stringResource(R.string.matchups_broken_badge),
                        style = BadgeStyle.ERROR,
                        icon = Icons.Filled.Warning,
                        modifier = Modifier.testTag(MatchupListTestTags.brokenBadge(overview.id)),
                    )
                }
                if (mark is AiMatchupMark.Generated) {
                    StatusBadge(
                        stringResource(R.string.ai_badge),
                        icon = SparklesIcon,
                        modifier = Modifier.testTag(MatchupListTestTags.aiBadge(overview.id)),
                    )
                    if (mark.isCopy) {
                        StatusBadge(
                            stringResource(R.string.matchups_copy_badge),
                            style = BadgeStyle.WARNING,
                            modifier = Modifier.testTag(MatchupListTestTags.copyBadge(overview.id)),
                        )
                    }
                }
            }
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                val notes = stringResource(
                    if (overview.hasNotes) R.string.matchups_has_notes else R.string.matchups_no_notes,
                )
                Text(stringResource(R.string.matchups_item_summary, stringResource(matchup.format.labelRes()), notes))
                Text(playOrderCounts(overview.validation))
                when (mark) {
                    is AiMatchupMark.Empty -> StatusLine(mark.reason.labelRes(), isError = false)
                    is AiMatchupMark.Generated ->
                        if (mark.isOutdated) StatusLine(R.string.ai_info_outdated_short, isError = false)
                    null -> Unit
                }
                when {
                    overview.needsReview -> StatusLine(R.string.matchups_needs_review, isError = true)
                    overview.validation.isUnbalanced -> StatusLine(R.string.matchups_unbalanced, isError = false)
                }
            }
        },
        trailingContent = if (isSelecting) null else ({ MatchupMenu(overview, actions) }),
    )
}

/** What is chosen, and what can be done with it. */
@Composable
private fun SelectionBar(count: Int, total: Int, actions: MatchupListActions) {
    Column(
        Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            stringResource(R.string.matchups_selected, count),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.testTag(MatchupListTestTags.SELECTED),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            PrimaryButton(onClick = actions.onBulkUpdate, modifier = Modifier.testTag(MatchupListTestTags.BULK_UPDATE)) {
                Icon(SparklesIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(Spacing.s))
                Text(stringResource(R.string.matchups_bulk_update))
            }
            if (count < total) {
                TertiaryButton(onClick = actions.onSelectAll) { Text(stringResource(R.string.matchups_select_all)) }
            }
            TertiaryButton(onClick = actions.onClearSelection) { Text(stringResource(R.string.action_cancel)) }
        }
    }
}

private fun PendingPlan.labelRes(): Int = when (this) {
    PendingPlan.NOT_REQUESTED -> R.string.matchups_pending_not_requested
    PendingPlan.API_ERROR -> R.string.matchups_pending_api
    PendingPlan.UNREADABLE -> R.string.matchups_pending_unreadable
    PendingPlan.INVALID -> R.string.matchups_pending_invalid
}

@Composable
private fun StatusLine(textRes: Int, isError: Boolean) {
    val color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(stringResource(textRes), color = color, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MatchupMenu(overview: MatchupOverview, actions: MatchupListActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        ThemedIconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag(MatchupListTestTags.menu(overview.id)),
        ) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_edit)) },
                onClick = { expanded = false; actions.onOpen(overview.id) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_copy)) },
                onClick = { expanded = false; actions.onCopy(overview) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                onClick = { expanded = false; actions.onDelete(overview) },
            )
        }
    }
}
