package ru.nyxsed.combobreaker.feature.backup.presentation

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.NoticeBanner
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupContents
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupPreview
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupProblem
import ru.nyxsed.combobreaker.feature.backup.domain.model.DuplicateDecks

object BackupTestTags {
    const val EXPORT = "backup_export"
    const val IMPORT = "backup_import"
    const val BUSY = "backup_busy"
    const val OUTCOME = "backup_outcome"
    const val CONFIRM = "backup_confirm"
    const val DUPLICATES = "backup_duplicates"
    fun duplicates(choice: DuplicateDecks) = "backup_duplicates_$choice"
}

private const val MIME_TYPE = "application/json"

@Composable
fun BackupScreen(onNavigateBack: () -> Unit, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Leaving would stop a running export or import.
    BackHandler(enabled = state.isBusy) {}

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME_TYPE)) { uri ->
        if (uri != null) viewModel.onExportTargetChosen(uri.toString())
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onImportFileChosen(uri.toString())
    }
    BackupContent(
        state = state,
        onNavigateBack = { if (!state.isBusy) onNavigateBack() },
        onExport = { saveFile.launch("combobreaker-backup-${LocalDate.now()}.json") },
        // Any type: not every file provider knows that a .json file is JSON.
        onImport = { openFile.launch(arrayOf("*/*")) },
        onDuplicatesChange = viewModel::onDuplicatesChange,
        onImportConfirm = viewModel::onImportConfirm,
        onImportDismiss = viewModel::onImportDismiss,
    )
}

@Composable
fun BackupContent(
    state: BackupUiState,
    onNavigateBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onDuplicatesChange: (DuplicateDecks) -> Unit,
    onImportConfirm: () -> Unit,
    onImportDismiss: () -> Unit,
) {
    ScreenScaffold(title = stringResource(R.string.backup_title), onNavigateBack = onNavigateBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            if (state.isBusy) {
                LinearProgressIndicator(
                    Modifier
                        .fillMaxWidth()
                        .testTag(BackupTestTags.BUSY),
                )
            }
            state.outcome?.let { Outcome(it) }

            SectionHeader(stringResource(R.string.backup_export_section))
            Body(stringResource(R.string.backup_export_description))
            Body(stringResource(R.string.backup_export_excluded))
            PrimaryButton(
                onClick = onExport,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.m)
                    .testTag(BackupTestTags.EXPORT),
            ) { Text(stringResource(R.string.backup_export)) }

            SectionHeader(stringResource(R.string.backup_import_section))
            Body(stringResource(R.string.backup_import_description))
            SecondaryButton(
                onClick = onImport,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.m)
                    .testTag(BackupTestTags.IMPORT),
            ) { Text(stringResource(R.string.backup_import)) }
        }
    }
    state.preview?.let { preview ->
        ImportDialog(preview, state.duplicates, onDuplicatesChange, onImportConfirm, onImportDismiss)
    }
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Spacing.m))
}

@Composable
private fun Outcome(outcome: BackupOutcome) {
    val text = when (outcome) {
        is BackupOutcome.Exported -> stringResource(R.string.backup_exported, contentsText(outcome.contents))
        is BackupOutcome.Imported -> {
            val added = stringResource(R.string.backup_imported, contentsText(outcome.report.added))
            val skipped = outcome.report.skippedDecks
            val skippedMetagames = outcome.report.skippedMetagames
            val skippedWishlist = outcome.report.skippedWishlist
            listOfNotNull(
                added,
                if (skipped == 0) null else stringResource(R.string.backup_imported_skipped, skipped),
                if (skippedMetagames == 0) {
                    null
                } else {
                    stringResource(R.string.backup_imported_skipped_metagames, skippedMetagames)
                },
                if (skippedWishlist == 0) {
                    null
                } else {
                    stringResource(R.string.backup_imported_skipped_wishlist, skippedWishlist)
                },
            ).joinToString("\n")
        }
        is BackupOutcome.Failed -> problemText(outcome.problem)
    }
    NoticeBanner(
        text,
        Modifier
            .padding(start = Spacing.m, end = Spacing.m, top = Spacing.s)
            .testTag(BackupTestTags.OUTCOME),
        isError = outcome is BackupOutcome.Failed,
    )
}

@Composable
private fun contentsText(contents: BackupContents): String = listOf(
    pluralStringResource(R.plurals.backup_decks, contents.decks, contents.decks),
    pluralStringResource(R.plurals.backup_matchups, contents.matchups, contents.matchups),
    pluralStringResource(R.plurals.backup_analyses, contents.analyses, contents.analyses),
    stringResource(R.string.backup_metagames, contents.metagames),
    pluralStringResource(R.plurals.backup_wishlist, contents.wishlist, contents.wishlist),
    pluralStringResource(R.plurals.backup_games, contents.games, contents.games),
).joinToString(", ")

@Composable
private fun problemText(problem: BackupProblem): String = when (problem) {
    BackupProblem.NotABackup -> stringResource(R.string.backup_error_not_backup)
    is BackupProblem.NewerVersion -> stringResource(R.string.backup_error_newer)
    BackupProblem.Damaged -> stringResource(R.string.backup_error_damaged)
    BackupProblem.TooLarge -> stringResource(R.string.backup_error_too_large)
    BackupProblem.FileAccess -> stringResource(R.string.backup_error_file)
    BackupProblem.Storage -> stringResource(R.string.error_storage)
}

@Composable
private fun ImportDialog(
    preview: BackupPreview,
    duplicates: DuplicateDecks,
    onDuplicatesChange: (DuplicateDecks) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val created = DateUtils.formatDateTime(
        LocalContext.current,
        preview.createdAtMillis,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_confirm_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(stringResource(R.string.backup_confirm_created, created))
                Text(stringResource(R.string.backup_confirm_contents, contentsText(preview.contents)))
                if (preview.duplicateDecks > 0) {
                    Column(
                        Modifier.testTag(BackupTestTags.DUPLICATES),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        Text(stringResource(R.string.backup_confirm_duplicates, preview.duplicateDecks))
                        ThemedSegmentedControl(
                            options = DuplicateDecks.entries,
                            selected = duplicates,
                            label = {
                                stringResource(
                                    if (it == DuplicateDecks.SKIP) R.string.backup_skip else R.string.backup_add_copy,
                                )
                            },
                            onSelected = onDuplicatesChange,
                            testTag = { BackupTestTags.duplicates(it) },
                        )
                        if (duplicates == DuplicateDecks.SKIP) {
                            Text(
                                stringResource(R.string.backup_skip_hint),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Text(stringResource(R.string.backup_confirm_safe), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TertiaryButton(onClick = onConfirm, modifier = Modifier.testTag(BackupTestTags.CONFIRM)) {
                Text(stringResource(R.string.backup_import_confirm))
            }
        },
        dismissButton = { TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
