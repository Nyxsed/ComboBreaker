package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedCheckbox
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedFilterChip
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidatePriority
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.BulletSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Notice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.SourceList
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.labelRes
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantSession
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidateChoice
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DiscoverySummary
import java.time.Instant

internal data class CandidateActions(
    val onToggle: (Int) -> Unit,
    val onRename: (Int, String) -> Unit,
    val onRemove: (Int) -> Unit,
    val onAdd: (name: String, description: String) -> Unit,
    val onConfirm: () -> Unit,
    /** The deck already has a matchup against an opponent of this name. */
    val isPrepared: (String) -> Boolean,
)

/**
 * The proposed opponents: the user chooses, renames, removes and adds; nothing is created here.
 *
 * @param candidates the candidates of the [session] that have no matchup yet; the others are only named.
 */
@Composable
internal fun CandidatesStep(
    session: AssistantSession,
    candidates: List<CandidateChoice>,
    actions: CandidateActions,
    modifier: Modifier,
) {
    var renamedId by rememberSaveable { mutableStateOf<Int?>(null) }
    var isAdding by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<CandidatePriority?>(null) }
    // The user's own opponents have no priority of the AI and are always shown.
    val shown = candidates.filter {
        filter == null || it.candidate.isAddedByUser || it.candidate.priority == filter
    }
    val selected = candidates.count { it.isSelected }
    val hidden = (session.candidates - candidates.toSet()).joinToString(", ") { it.candidate.name }

    Column(modifier) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .testTag(AssistantTestTags.CANDIDATES),
            contentPadding = PaddingValues(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            item(key = "intro") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(stringResource(R.string.ai_candidates_intro), style = MaterialTheme.typography.bodyMedium)
                    session.discoverySummary?.let { Freshness(it) }
                    if (hidden.isNotEmpty()) {
                        Notice(
                            stringResource(R.string.ai_candidates_prepared, hidden),
                            Modifier.testTag(AssistantTestTags.PREPARED),
                        )
                    }
                    PriorityFilter(filter, onFilterChange = { filter = it })
                    SelectionButtons(shown, onToggle = actions.onToggle)
                }
            }
            if (shown.isEmpty()) {
                item(key = "none") { Text(stringResource(R.string.ai_candidates_none_shown)) }
            }
            items(shown, key = { it.id }) { choice ->
                CandidateCard(
                    choice = choice,
                    onToggle = { actions.onToggle(choice.id) },
                    onRename = { renamedId = choice.id },
                    onRemove = { actions.onRemove(choice.id) },
                )
            }
            item(key = "add") {
                SecondaryButton(
                    onClick = { isAdding = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(AssistantTestTags.ADD_CANDIDATE),
                ) { Text(stringResource(R.string.ai_add_candidate)) }
            }
            session.discoverySummary?.let { summary ->
                item(key = "summary") {
                    Column {
                        BulletSection(stringResource(R.string.ai_assumptions), summary.assumptions)
                        BulletSection(stringResource(R.string.ai_model_warnings), summary.warnings)
                        if (summary.sources.isNotEmpty()) {
                            SourceList(summary.sources, summary.sourceOrigin)
                        }
                    }
                }
            }
        }
        PrimaryButton(
            onClick = actions.onConfirm,
            enabled = selected > 0,
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.m)
                .testTag(AssistantTestTags.CONFIRM_CANDIDATES),
        ) { Text(stringResource(R.string.ai_create_plans, selected)) }
    }

    candidates.firstOrNull { it.id == renamedId }?.let { choice ->
        NameDialog(
            title = stringResource(R.string.ai_rename_candidate),
            initialName = choice.candidate.name,
            withDescription = false,
            isPrepared = actions.isPrepared,
            onConfirm = { name, _ ->
                actions.onRename(choice.id, name)
                renamedId = null
            },
            onDismiss = { renamedId = null },
        )
    }
    if (isAdding) {
        NameDialog(
            title = stringResource(R.string.ai_add_candidate),
            initialName = "",
            withDescription = true,
            isPrepared = actions.isPrepared,
            onConfirm = { name, description ->
                actions.onAdd(name, description)
                isAdding = false
            },
            onDismiss = { isAdding = false },
        )
    }
}

/** When the list was obtained and what it rests on. */
@Composable
private fun Freshness(summary: DiscoverySummary) {
    val basis = stringResource(
        when {
            summary.isSearchReported -> R.string.ai_fresh_searched
            summary.knowledgeMode == KnowledgeMode.MODEL_KNOWLEDGE -> R.string.ai_fresh_model
            summary.interaction == AIInteractionMode.MANUAL -> R.string.ai_fresh_asked
            else -> R.string.ai_search_missing
        },
    )
    val received = if (summary.receivedAtMillis > 0) {
        stringResource(
            R.string.ai_fresh_received,
            Instant.ofEpochMilli(summary.receivedAtMillis).formatAsLocalDateTime(),
        )
    } else {
        null
    }
    Notice(listOfNotNull(received, basis).joinToString("\n"), Modifier.testTag(AssistantTestTags.FRESHNESS))
}

@Composable
private fun PriorityFilter(selected: CandidatePriority?, onFilterChange: (CandidatePriority?) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        (listOf<CandidatePriority?>(null) + CandidatePriority.entries).forEach { priority ->
            ThemedFilterChip(
                selected = priority == selected,
                onClick = { onFilterChange(priority) },
                label = { Text(stringResource(priority?.labelRes() ?: R.string.ai_filter_all)) },
                modifier = Modifier.testTag(AssistantTestTags.filter(priority)),
            )
        }
    }
}

/** Chooses or clears all the candidates that the filter shows; the others stay as they are. */
@Composable
private fun SelectionButtons(shown: List<CandidateChoice>, onToggle: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        TertiaryButton(
            onClick = { shown.filterNot { it.isSelected }.forEach { onToggle(it.id) } },
            enabled = shown.any { !it.isSelected },
            modifier = Modifier.testTag(AssistantTestTags.SELECT_SHOWN),
        ) { Text(stringResource(R.string.ai_select_shown)) }
        TertiaryButton(
            onClick = { shown.filter { it.isSelected }.forEach { onToggle(it.id) } },
            enabled = shown.any { it.isSelected },
        ) { Text(stringResource(R.string.ai_clear_shown)) }
    }
}

@Composable
private fun CandidateCard(
    choice: CandidateChoice,
    onToggle: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
) {
    val candidate = choice.candidate
    ContentCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .toggleable(choice.isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
                        .testTag(AssistantTestTags.candidate(candidate.name)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    ThemedCheckbox(checked = choice.isSelected, onCheckedChange = null)
                    Text(candidate.name, style = MaterialTheme.typography.titleMedium)
                }
                ThemedIconButton(onClick = onRename) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.ai_rename_candidate))
                }
                ThemedIconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }
            if (candidate.isAddedByUser) {
                StatusBadge(stringResource(R.string.ai_added_by_you))
                if (candidate.description.isNotEmpty()) Text(candidate.description)
            } else {
                StatusBadge(stringResource(R.string.ai_priority, stringResource(candidate.priority.labelRes())))
                ManaText(candidate.description, style = MaterialTheme.typography.bodyMedium)
                Labeled(R.string.ai_why_prepare, candidate.whyPrepare)
                Labeled(R.string.ai_deck_reason, candidate.deckReason)
                Labeled(R.string.ai_basis, candidate.basis)
                if (candidate.sources.isNotEmpty()) {
                    // Only answers of external AIs keep sources per candidate.
                    SourceList(candidate.sources, SourceOrigin.STATED_BY_AI)
                }
            }
        }
    }
}

@Composable
private fun Labeled(label: Int, value: String) {
    if (value.isBlank()) return
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        ManaText(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun NameDialog(
    title: String,
    initialName: String,
    withDescription: Boolean,
    isPrepared: (String) -> Boolean,
    onConfirm: (name: String, description: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var description by rememberSaveable { mutableStateOf("") }
    val isTaken = name.isNotBlank() && isPrepared(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                ThemedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.ai_opponent)) },
                    supportingText = if (isTaken) {
                        { Text(stringResource(R.string.ai_candidate_taken)) }
                    } else {
                        null
                    },
                    isError = isTaken,
                    singleLine = true,
                    modifier = Modifier.testTag(AssistantTestTags.DIALOG_NAME),
                )
                if (withDescription) {
                    ThemedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(stringResource(R.string.ai_candidate_description)) },
                    )
                }
            }
        },
        confirmButton = {
            TertiaryButton(
                onClick = { onConfirm(name, description) },
                enabled = name.isNotBlank() && !isTaken,
                modifier = Modifier.testTag(AssistantTestTags.DIALOG_CONFIRM),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
