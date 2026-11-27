package ru.nyxsed.combobreaker.feature.matchups.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupOverview
import ru.nyxsed.combobreaker.core.ui.labelRes

object MatchupListTestTags {
    const val ADD = "matchups_add"
    const val SEARCH = "matchups_search"
    fun item(matchupId: Long) = "matchup_item_$matchupId"
    fun menu(matchupId: Long) = "matchup_menu_$matchupId"
}

data class MatchupListActions(
    val onQueryChange: (String) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onOpen: (matchupId: Long) -> Unit = {},
    val onCopy: (MatchupOverview) -> Unit = {},
    val onDelete: (MatchupOverview) -> Unit = {},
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
    /** Matchups of the AI assistant: `true` if made for an earlier version of the deck. */
    aiMatchups: Map<Long, Boolean> = emptyMap(),
) {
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
        MatchupListItem(overview, actions, aiMatchups[overview.id])
        HorizontalDivider()
    }
}

@Composable
private fun MatchupListItem(overview: MatchupOverview, actions: MatchupListActions, aiOutdated: Boolean?) {
    val matchup = overview.plan.matchup
    ListItem(
        modifier = Modifier
            .clickable { actions.onOpen(overview.id) }
            .testTag(MatchupListTestTags.item(overview.id)),
        headlineContent = { Text(matchup.opponentName) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                val notes = stringResource(
                    if (overview.hasNotes) R.string.matchups_has_notes else R.string.matchups_no_notes,
                )
                Text(
                    stringResource(
                        R.string.matchups_item_summary,
                        stringResource(matchup.format.labelRes()),
                        overview.validation.totalIn,
                        overview.validation.totalOut,
                        notes,
                    ),
                )
                when (aiOutdated) {
                    true -> StatusLine(R.string.ai_info_outdated_short, isError = false)
                    false -> Text(stringResource(R.string.ai_info_title), style = MaterialTheme.typography.bodySmall)
                    null -> Unit
                }
                when {
                    overview.needsReview -> StatusLine(R.string.matchups_needs_review, isError = true)
                    overview.validation.isUnbalanced -> StatusLine(R.string.matchups_unbalanced, isError = false)
                }
            }
        },
        trailingContent = { MatchupMenu(overview, actions) },
    )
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
