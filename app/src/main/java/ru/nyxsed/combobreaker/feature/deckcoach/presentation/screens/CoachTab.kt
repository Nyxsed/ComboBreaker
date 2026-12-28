package ru.nyxsed.combobreaker.feature.deckcoach.presentation.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.AiJobRow
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.NoticeBanner
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.SparklesIcon
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedFilterChip
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachReportDiffCalculator
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SavedDeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.ChapterListScope
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.ChapterSelector
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.CoachCards
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.CoachChapter
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.CoachDiffCard
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.coachReport
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.displayName
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.rememberChapterSelectorState
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachTabUiState
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachTabViewModel

object CoachTabTestTags {
    const val LIST = "coach_list"
    const val GENERATE = "coach_generate"
    const val OUTDATED = "coach_outdated"
    const val VERSIONS = "coach_versions"
    const val MY_NOTES = "coach_my_notes"
    const val EDIT_NOTES = "coach_edit_notes"
    const val DELETE = "coach_delete"
    const val DELETE_CONFIRM = "coach_delete_confirm"
    fun version(id: Long) = "coach_version_$id"
}

/**
 * @param userNotes the player's own notes about the deck; kept apart from everything the AI
 *   wrote, and only the player changes them.
 */
@Composable
fun CoachPanel(
    userNotes: String?,
    onEditNotes: () -> Unit,
    onGenerate: () -> Unit,
    onOpenCard: (cardId: Long) -> Unit,
    viewModel: CoachTabViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val modifier = Modifier.fillMaxSize()
    UiStateContent(state = state.content, modifier = modifier, onRetry = viewModel::onRetry) { data ->
        CoachTabContent(
            state = state,
            cards = CoachCards(data.snapshot, onOpenCard),
            reports = data.reports,
            userNotes = userNotes,
            onEditNotes = onEditNotes,
            onGenerate = {
                viewModel.onGenerate()
                onGenerate()
            },
            onVersionSelected = viewModel::onVersionSelected,
            onDelete = viewModel::onDelete,
            onJobCancel = viewModel::onJobCancel,
            onJobHide = viewModel::onJobHide,
            modifier = modifier,
        )
    }
}

@Composable
private fun CoachTabContent(
    state: CoachTabUiState,
    cards: CoachCards,
    reports: List<SavedDeckCoachReport>,
    userNotes: String?,
    onEditNotes: () -> Unit,
    onGenerate: () -> Unit,
    onVersionSelected: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onJobCancel: (Long) -> Unit,
    onJobHide: (Long) -> Unit,
    modifier: Modifier,
) {
    val shown = state.shown
    var isDeleting by remember { mutableStateOf(false) }
    if (isDeleting && shown != null) {
        AlertDialog(
            onDismissRequest = { isDeleting = false },
            title = { Text(stringResource(R.string.coach_delete_title)) },
            text = { Text(stringResource(R.string.coach_delete_message)) },
            confirmButton = {
                DestructiveButton(
                    onClick = {
                        isDeleting = false
                        onDelete(shown.id)
                    },
                    modifier = Modifier.testTag(CoachTabTestTags.DELETE_CONFIRM),
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TertiaryButton(onClick = { isDeleting = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    val listState = rememberLazyListState()
    val chapters = remember { mutableListOf<CoachChapter>() }
    val selector = rememberChapterSelectorState()
    val previous = shown?.let { current ->
        reports.getOrNull(reports.indexOfFirst { it.id == current.id } + 1)
    }
    val diff = if (shown != null && previous != null) {
        remember(previous.id, shown.id) { CoachReportDiffCalculator.compare(previous.report, shown.report) }
    } else {
        null
    }
    Box(modifier) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .nestedScroll(selector)
                .testTag(CoachTabTestTags.LIST),
            state = listState,
            contentPadding = PaddingValues(bottom = Spacing.l),
        ) {
            with(ChapterListScope(this, chapters)) {
                items(state.jobs, key = { "job_${it.id}" }) { job ->
                    AiJobRow(
                        job,
                        onCancel = { onJobCancel(job.id) },
                        onHide = { onJobHide(job.id) },
                        modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
                    )
                }
                if (shown == null) {
                    item(key = "empty") {
                        EmptyState(
                            title = stringResource(R.string.coach_empty_title),
                            message = stringResource(R.string.coach_empty_message),
                            icon = SparklesIcon,
                            modifier = Modifier.fillParentMaxHeight(0.7f),
                            action = { GenerateButton(R.string.coach_generate, onGenerate) },
                        )
                    }
                } else {
                    item(key = "top") {
                        Column(
                            Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                            verticalArrangement = Arrangement.spacedBy(Spacing.s),
                        ) {
                            StatusBadge(stringResource(R.string.coach_source_ai))
                            if (state.isOutdated) {
                                NoticeBanner(
                                    stringResource(R.string.coach_outdated),
                                    Modifier.testTag(CoachTabTestTags.OUTDATED),
                                )
                            }
                            GenerateButton(R.string.coach_regenerate, onGenerate, Modifier.fillMaxWidth())
                        }
                    }
                    if (reports.size > 1) versions(reports, shown.id, onVersionSelected)
                    if (diff != null) item(key = "diff") { CoachDiffCard(diff) }
                    coachReport(shown.report, cards, ::chapter)
                    // At the very end of the analysis, far from the buttons that are pressed often.
                    item(key = "delete") {
                        TertiaryButton(
                            onClick = { isDeleting = true },
                            modifier = Modifier
                                .padding(horizontal = Spacing.m, vertical = Spacing.m)
                                .testTag(CoachTabTestTags.DELETE),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(Spacing.s))
                            Text(stringResource(R.string.coach_delete))
                        }
                    }
                }
                if (shown != null) chapter(R.string.coach_my_notes)
                myNotes(userNotes, onEditNotes)
            }
        }
        if (shown != null) {
            ChapterSelector(
                selector,
                chapters,
                listState,
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(Spacing.s),
            )
        }
    }
}

@Composable
private fun GenerateButton(label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PrimaryButton(onClick = onClick, modifier = modifier.testTag(CoachTabTestTags.GENERATE)) {
        Icon(SparklesIcon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Spacing.s))
        Text(stringResource(label))
    }
}

/** Earlier analyses stay available to read. */
private fun LazyListScope.versions(
    reports: List<SavedDeckCoachReport>,
    shownId: Long,
    onSelected: (Long) -> Unit,
) {
    item(key = "versions") {
        val context = LocalContext.current
        Column(Modifier.testTag(CoachTabTestTags.VERSIONS)) {
            SectionHeader(stringResource(R.string.coach_versions))
            FlowRow(
                Modifier.padding(horizontal = Spacing.m),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                reports.forEach { saved ->
                    ThemedFilterChip(
                        selected = saved.id == shownId,
                        onClick = { onSelected(saved.id) },
                        label = {
                            val generation = saved.report.generation
                            val date = DateUtils.formatDateTime(
                                context,
                                generation.createdAtMillis,
                                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or
                                    DateUtils.FORMAT_ABBREV_MONTH,
                            )
                            val how = if (generation.interaction == AIInteractionMode.MANUAL) {
                                stringResource(R.string.ai_version_manual)
                            } else {
                                generation.model?.takeIf { it.isNotBlank() }
                                    ?: generation.provider?.displayName().orEmpty()
                            }
                            Text(listOf(date, how).filter { it.isNotBlank() }.joinToString(" · "))
                        },
                        modifier = Modifier.testTag(CoachTabTestTags.version(saved.id)),
                    )
                }
            }
        }
    }
}

private fun LazyListScope.myNotes(notes: String?, onEdit: () -> Unit) {
    item(key = "my_notes") {
        Column(Modifier.testTag(CoachTabTestTags.MY_NOTES)) {
            SectionHeader(stringResource(R.string.coach_my_notes))
            ListItem(
                headlineContent = { ManaText(notes ?: stringResource(R.string.coach_no_my_notes)) },
                supportingContent = { Text(stringResource(R.string.coach_my_notes_hint)) },
                trailingContent = {
                    ThemedIconButton(onClick = onEdit, modifier = Modifier.testTag(CoachTabTestTags.EDIT_NOTES)) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.deck_details_edit_notes))
                    }
                },
            )
        }
    }
}
