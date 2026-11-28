package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.ResolvedChange
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.BulletSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Notice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.SourceList
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.displayName
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.labelRes
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.planErrorText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.planWarningText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.PlanStatus
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.PlanView
import java.time.Instant

/** Counters of a batch of plans. */
internal data class BatchProgress(val done: Int, val remaining: Int, val failed: Int) {
    companion object {
        fun of(plans: List<PlanView>) = BatchProgress(
            done = plans.count { it.status == PlanStatus.READY || it.status == PlanStatus.SAVED },
            remaining = plans.count {
                it.status == PlanStatus.AWAITING_ANSWER || it.status == PlanStatus.GENERATING
            },
            failed = plans.count { it.status == PlanStatus.FAILED || it.status == PlanStatus.INVALID },
        )
    }
}

/** The plans of the chosen opponents; each succeeds or fails on its own. */
@Composable
internal fun BatchStep(
    plans: List<PlanView>,
    onOpen: (Int) -> Unit,
    modifier: Modifier,
    generationControls: @Composable () -> Unit = {},
    itemAction: @Composable (PlanView) -> Unit = {},
) {
    val progress = BatchProgress.of(plans)
    LazyColumn(
        modifier = modifier.testTag(AssistantTestTags.BATCH),
        contentPadding = PaddingValues(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        item(key = "progress") {
            Text(
                stringResource(R.string.ai_batch_progress, progress.done, progress.remaining, progress.failed),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag(AssistantTestTags.PROGRESS),
            )
        }
        item(key = "controls") { generationControls() }
        items(plans, key = { it.item.id }) { plan ->
            ContentCard(
                onClick = { onOpen(plan.item.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AssistantTestTags.plan(plan.item.parameters.opponentName)),
            ) {
                Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        plan.draft?.matchupName ?: plan.item.parameters.opponentName,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    StatusBadge(stringResource(plan.status.labelRes()))
                    itemAction(plan)
                }
            }
        }
    }
}

internal data class PreviewActions(
    val onSave: () -> Unit,
    val onEdit: () -> Unit,
    val onRegenerate: () -> Unit,
    val onDiscard: () -> Unit,
)

/** Everything about one result before it may be saved. */
@Composable
internal fun PreviewStep(
    snapshot: DeckSnapshot,
    plan: PlanView,
    isSaving: Boolean,
    actions: PreviewActions,
    modifier: Modifier,
) {
    val draft = plan.draft ?: return
    val validation = plan.validation ?: return
    Column(modifier) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .testTag(AssistantTestTags.PREVIEW),
            contentPadding = PaddingValues(bottom = Spacing.m),
        ) {
            item(key = "info") { MatchupInformation(snapshot, plan) }
            item(key = "problems") {
                Column(
                    Modifier.padding(horizontal = Spacing.m),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    validation.errors.forEach {
                        Notice(planErrorText(it), Modifier.testTag(AssistantTestTags.VALIDATION_ERROR), isError = true)
                    }
                    validation.warnings.forEach { Notice(planWarningText(it)) }
                    if (plan.isSearchMissing) {
                        Notice(
                            stringResource(R.string.ai_search_missing),
                            Modifier.testTag(AssistantTestTags.SEARCH_MISSING),
                        )
                    }
                    if (plan.ignoredSources > 0) {
                        Notice(stringResource(R.string.ai_sources_ignored, plan.ignoredSources))
                    }
                }
            }
            PlayOrder.entries.forEach { order ->
                item(key = "order_$order") {
                    Text(
                        stringResource(order.labelRes()),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .padding(horizontal = Spacing.m, vertical = Spacing.s)
                            .testTag(AssistantTestTags.order(order)),
                    )
                }
                val own = validation.changes(order)
                changes(order, own.filter { it.isIn }, isIn = true, total = validation.totalIn(order))
                changes(order, own.filter { !it.isIn }, isIn = false, total = validation.totalOut(order))
                item(key = "game_plan_$order") {
                    SectionHeader(stringResource(R.string.ai_game_plan))
                    ManaText(
                        draft.variant(order).gamePlan,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = Spacing.m),
                    )
                }
            }
            if (draft.notes.isNotBlank()) {
                item(key = "notes") {
                    SectionHeader(stringResource(R.string.ai_notes))
                    ManaText(
                        draft.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = Spacing.m),
                    )
                }
            }
            item(key = "assumptions") {
                BulletSection(stringResource(R.string.ai_assumptions), draft.assumptions)
                BulletSection(stringResource(R.string.ai_model_warnings), draft.warnings)
            }
            val wantsSources = plan.item.parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH
            if (wantsSources || draft.sources.isNotEmpty()) {
                item(key = "sources") {
                    SectionHeader(stringResource(R.string.ai_sources))
                    SourceList(draft.sources, draft.sourceOrigin, Modifier.padding(horizontal = Spacing.m))
                    if (draft.sourceOrigin == SourceOrigin.NONE) {
                        Notice(
                            stringResource(R.string.ai_web_without_sources),
                            Modifier.padding(horizontal = Spacing.m),
                        )
                    }
                }
            }
            draft.generation?.let { generation ->
                item(key = "generation") { GenerationLine(generation, Modifier.padding(Spacing.m)) }
            }
        }
        HorizontalDivider()
        PreviewButtons(plan, isSaving, actions)
    }
}

@Composable
private fun MatchupInformation(snapshot: DeckSnapshot, plan: PlanView) {
    val draft = plan.draft ?: return
    val parameters = plan.item.parameters
    Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(draft.matchupName, style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(snapshot.format.labelRes()),
            style = MaterialTheme.typography.bodyMedium,
        )
        val opponent = when {
            parameters.opponentDecklist.isNotBlank() -> stringResource(R.string.ai_opponent_list_given)
            else -> stringResource(R.string.ai_opponent_by_archetype)
        }
        Text(opponent, style = MaterialTheme.typography.bodySmall)
        if (parameters.opponentDescription.isNotBlank()) {
            ManaText(parameters.opponentDescription, style = MaterialTheme.typography.bodySmall)
        }
        if (plan.status == PlanStatus.SAVED) {
            StatusBadge(stringResource(R.string.ai_status_saved), Modifier.testTag(AssistantTestTags.SAVED))
        }
    }
}

private fun LazyListScope.changes(order: PlayOrder, changes: List<ResolvedChange>, isIn: Boolean, total: Int) {
    item(key = "changes_${order}_$isIn") {
        SectionHeader(stringResource(if (isIn) R.string.matchup_editor_in else R.string.matchup_editor_out, total))
        if (changes.isEmpty()) {
            Text(
                stringResource(if (isIn) R.string.play_plan_nothing_in else R.string.play_plan_nothing_out),
                modifier = Modifier.padding(horizontal = Spacing.m),
            )
        }
    }
    items(changes, key = { "change_${order}_${it.isIn}_${it.card.ref}" }) { change -> ChangeRow(change) }
}

/** "Copies, picture, name" and why. */
@Composable
private fun ChangeRow(change: ResolvedChange) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = Spacing.xs)
            .testTag(AssistantTestTags.change(change.playOrder, change.isIn, change.card.name)),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.Top,
    ) {
        Text(change.quantity.toString(), style = MaterialTheme.typography.titleLarge)
        CardImage(
            urls = rememberCardImageUrls(change.card.name, change.card.printing),
            cardName = change.card.name,
            modifier = Modifier.width(44.dp),
            compact = true,
            enlargeOnClick = true,
        )
        Column(Modifier.weight(1f)) {
            Text(change.card.name, style = MaterialTheme.typography.titleMedium)
            ManaText(change.reason, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun GenerationLine(generation: GenerationInfo, modifier: Modifier = Modifier) {
    val how = if (generation.interaction == AIInteractionMode.MANUAL) {
        stringResource(R.string.ai_generated_manual)
    } else {
        stringResource(
            R.string.ai_generated_api,
            generation.provider?.displayName().orEmpty(),
            generation.model.orEmpty(),
        )
    }
    val knowledge = stringResource(
        when {
            generation.usedWebResearch -> R.string.ai_used_web
            generation.knowledgeMode == KnowledgeMode.WEB_RESEARCH &&
                generation.interaction == AIInteractionMode.MANUAL -> R.string.ai_web_asked
            else -> R.string.ai_knowledge_model
        },
    )
    Column(modifier) {
        if (!generation.usedWebResearch) {
            Text(stringResource(R.string.ai_fresh_unverified), style = MaterialTheme.typography.bodySmall)
        }
        Text(how, style = MaterialTheme.typography.bodySmall)
        Text(
            listOf(knowledge, Instant.ofEpochMilli(generation.generatedAtMillis).formatAsLocalDateTime())
                .joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun PreviewButtons(plan: PlanView, isSaving: Boolean, actions: PreviewActions) {
    Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
        if (plan.status == PlanStatus.SAVED) {
            PrimaryButton(
                onClick = actions.onEdit,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AssistantTestTags.EDIT),
            ) { Text(stringResource(R.string.ai_open_in_editor)) }
        } else {
            PrimaryButton(
                onClick = actions.onSave,
                enabled = plan.status == PlanStatus.READY && !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AssistantTestTags.SAVE),
            ) { Text(stringResource(R.string.ai_save_matchup)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (plan.status != PlanStatus.SAVED) {
                SecondaryButton(
                    onClick = actions.onEdit,
                    enabled = plan.status == PlanStatus.READY,
                    modifier = Modifier.testTag(AssistantTestTags.EDIT),
                ) { Text(stringResource(R.string.action_edit)) }
            }
            TertiaryButton(onClick = actions.onRegenerate, modifier = Modifier.testTag(AssistantTestTags.REGENERATE)) {
                Text(stringResource(R.string.ai_regenerate))
            }
            TertiaryButton(onClick = actions.onDiscard, modifier = Modifier.testTag(AssistantTestTags.DISCARD)) {
                Text(stringResource(R.string.ai_discard))
            }
        }
    }
}
