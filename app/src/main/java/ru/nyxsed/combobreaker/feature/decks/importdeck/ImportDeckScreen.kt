package ru.nyxsed.combobreaker.feature.decks.importdeck

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ErrorState
import ru.nyxsed.combobreaker.core.designsystem.component.InfoCard
import ru.nyxsed.combobreaker.core.designsystem.component.LoadingState
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.DeckFormatDropdown
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.feature.decks.diff.DeckDiffDialog
import ru.nyxsed.combobreaker.feature.decks.validation.text
import ru.nyxsed.combobreaker.feature.photo.PhotoIconButton
import ru.nyxsed.combobreaker.feature.photo.PhotoState
import ru.nyxsed.combobreaker.feature.photo.PhotoStatus
import ru.nyxsed.combobreaker.feature.photo.PhotoViewModel

object ImportDeckTestTags {
    const val LINK = "import_link"
    const val TEXT = "import_text"
    const val NAME = "import_name"
    const val SUBMIT = "import_submit"
    const val ERROR = "import_error"
}

@Composable
fun ImportDeckScreen(
    onNavigateBack: () -> Unit,
    onFinished: (deckId: Long, isUpdate: Boolean) -> Unit,
    viewModel: ImportDeckViewModel = hiltViewModel(),
    photoViewModel: PhotoViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val photo by photoViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(photo) {
        val read = photo as? PhotoState.DeckRead ?: return@LaunchedEffect
        viewModel.onPhotoCards(read.deck.cards)
        photoViewModel.onDeckTaken()
    }
    // A photo waits here until the user agrees to send it.
    var photoToSend by rememberSaveable { mutableStateOf<String?>(null) }
    photoToSend?.let { uri ->
        AlertDialog(
            onDismissRequest = { photoToSend = null },
            title = { Text(stringResource(R.string.photo_confirm_title)) },
            text = { Text(stringResource(R.string.photo_confirm_text)) },
            confirmButton = {
                TertiaryButton(onClick = {
                    photoToSend = null
                    photoViewModel.onDeckPhoto(uri)
                }) { Text(stringResource(R.string.photo_confirm_send)) }
            },
            dismissButton = {
                TertiaryButton(onClick = { photoToSend = null }) { Text(stringResource(R.string.photo_confirm_cancel)) }
            },
        )
    }
    // Said once, also if the screen is recreated while the deck is loading.
    val context = LocalContext.current
    var isClipboardAnnounced by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.isFromClipboard) {
        if (state.isFromClipboard && !isClipboardAnnounced) {
            isClipboardAnnounced = true
            Toast.makeText(context, R.string.import_from_clipboard, Toast.LENGTH_LONG).show()
        }
    }
    // Without warnings there is nothing to show: continue right away.
    LaunchedEffect(state.result) {
        val result = state.result
        if (result != null && !result.needsAttention) {
            if (result.isUnchanged) Toast.makeText(context, R.string.import_unchanged, Toast.LENGTH_SHORT).show()
            onFinished(result.deckId, state.isUpdate)
        }
    }
    ImportDeckContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onModeChange = viewModel::onModeChange,
        onLinkChange = viewModel::onLinkChange,
        onTextChange = viewModel::onTextChange,
        onNameChange = viewModel::onNameChange,
        onFormatChange = viewModel::onFormatChange,
        onSubmit = viewModel::onSubmit,
        onResultAcknowledged = { result -> onFinished(result.deckId, state.isUpdate) },
        onUpdateConfirm = viewModel::onUpdateConfirm,
        onUpdateDismiss = viewModel::onUpdateDismiss,
        photoButton = { modifier ->
            PhotoIconButton(
                description = stringResource(R.string.photo_deck_camera),
                onPhoto = { photoToSend = it },
                modifier = modifier,
                enabled = !state.isImporting && photo != PhotoState.Working,
            )
        },
        photoStatus = { PhotoStatus(photo) },
    )
}

@Composable
fun ImportDeckContent(
    state: ImportDeckUiState,
    onNavigateBack: () -> Unit,
    onModeChange: (ImportInputKind) -> Unit,
    onLinkChange: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onFormatChange: (DeckFormat) -> Unit,
    onSubmit: () -> Unit,
    onResultAcknowledged: (ImportResult) -> Unit,
    onUpdateConfirm: () -> Unit = {},
    onUpdateDismiss: () -> Unit = {},
    photoButton: @Composable (Modifier) -> Unit = {},
    photoStatus: @Composable () -> Unit = {},
) {
    ScreenScaffold(
        title = stringResource(if (state.isUpdate) R.string.import_title_update else R.string.import_title_new),
        onNavigateBack = onNavigateBack,
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            state.isLoadingDeck -> LoadingState(modifier)
            state.loadError != null -> ErrorState(stringResource(state.loadError.messageRes()), modifier)
            else -> ImportForm(state, modifier, onModeChange, onLinkChange, onTextChange, onNameChange, onFormatChange, onSubmit, photoButton, photoStatus)
        }
    }

    state.pendingDiff?.let { diff ->
        DeckDiffDialog(
            diff = diff,
            title = stringResource(R.string.diff_title_update),
            confirmText = stringResource(R.string.diff_apply),
            onConfirm = onUpdateConfirm,
            onDismiss = onUpdateDismiss,
        )
    }

    val result = state.result
    if (result != null && result.needsAttention) {
        AlertDialog(
            onDismissRequest = { onResultAcknowledged(result) },
            title = { Text(stringResource(R.string.import_done_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    result.warnings.forEach { Text("• " + warningText(it)) }
                    result.ruleIssues.forEach {
                        Text("• " + it.text(), color = MaterialTheme.colorScheme.error)
                    }
                    if (result.matchupsNeedingReview.isNotEmpty()) {
                        val names = result.matchupsNeedingReview.joinToString(", ")
                        Text("• " + stringResource(R.string.import_warning_matchups, names))
                    }
                }
            },
            confirmButton = {
                TertiaryButton(onClick = { onResultAcknowledged(result) }) { Text(stringResource(R.string.import_done_open)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportForm(
    state: ImportDeckUiState,
    modifier: Modifier,
    onModeChange: (ImportInputKind) -> Unit,
    onLinkChange: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onFormatChange: (DeckFormat) -> Unit,
    onSubmit: () -> Unit,
    photoButton: @Composable (Modifier) -> Unit,
    photoStatus: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (!state.isUpdate) {
            ThemedSegmentedControl(
                options = ImportInputKind.entries,
                selected = state.mode,
                label = {
                    stringResource(
                        if (it == ImportInputKind.LINK) R.string.import_mode_link else R.string.import_mode_text,
                    )
                },
                onSelected = onModeChange,
                enabled = !state.isImporting,
            )
        } else {
            InfoNote(stringResource(R.string.import_update_info))
        }

        when (state.mode) {
            ImportInputKind.LINK -> {
                ThemedTextField(
                    value = state.link,
                    onValueChange = onLinkChange,
                    label = { Text(stringResource(R.string.import_link_label)) },
                    placeholder = { Text(stringResource(R.string.import_link_placeholder)) },
                    singleLine = true,
                    enabled = !state.isImporting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(ImportDeckTestTags.LINK),
                )
                InfoNote(stringResource(R.string.import_link_info))
            }
            ImportInputKind.TEXT -> {
                Box {
                    ThemedTextField(
                        value = state.text,
                        onValueChange = onTextChange,
                        label = { Text(stringResource(R.string.import_text_label)) },
                        placeholder = { Text(stringResource(R.string.import_text_hint)) },
                        minLines = 8,
                        enabled = !state.isImporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(ImportDeckTestTags.TEXT),
                    )
                    // A photo adds to a new deck only: an update replaces the list as a whole.
                    if (!state.isUpdate) photoButton(Modifier.align(Alignment.BottomEnd))
                }
                photoStatus()
                InfoNote(stringResource(R.string.import_text_info))
            }
        }

        // A link source (Moxfield) provides name and format itself.
        if (state.mode == ImportInputKind.TEXT) {
            ThemedTextField(
                value = state.name,
                onValueChange = onNameChange,
                label = { Text(stringResource(R.string.import_name_label)) },
                supportingText = { Text(stringResource(R.string.import_name_supporting)) },
                singleLine = true,
                enabled = !state.isImporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ImportDeckTestTags.NAME),
            )

            DeckFormatDropdown(state.format, onFormatChange = onFormatChange, enabled = !state.isImporting)
        }

        state.error?.let { error ->
            Text(
                stringResource(error.messageRes()),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(ImportDeckTestTags.ERROR),
            )
        }

        PrimaryButton(
            onClick = onSubmit,
            enabled = state.canSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(ImportDeckTestTags.SUBMIT),
        ) {
            if (state.isImporting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(if (state.isUpdate) R.string.import_submit_update else R.string.import_submit_new))
            }
        }
    }
}

@Composable
private fun InfoNote(text: String) {
    InfoCard(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(Spacing.m)) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(text, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun warningText(warning: ImportWarning): String = when (warning) {
    is ImportWarning.UnrecognizedLines -> stringResource(
        R.string.import_warning_unrecognized,
        warning.lines.size,
        warning.lines.take(MAX_LINES_SHOWN).joinToString("; ") + if (warning.lines.size > MAX_LINES_SHOWN) "; …" else "",
    )
    is ImportWarning.SectionsUnavailable -> stringResource(
        R.string.import_warning_sections,
        DeckBoard.entries.filter { it in warning.boards }.map { stringResource(it.labelRes()) }.joinToString(", "),
    )
    is ImportWarning.UnsupportedSections -> stringResource(
        R.string.import_warning_unsupported_sections,
        warning.names.joinToString(", "),
    )
    ImportWarning.LimitedFallbackUsed -> stringResource(R.string.import_warning_fallback)
    ImportWarning.CompanionMergedIntoMain -> stringResource(R.string.import_warning_companion)
    is ImportWarning.CardsNotFound -> stringResource(
        R.string.import_warning_cards_not_found,
        warning.names.take(MAX_LINES_SHOWN).joinToString("; ") + if (warning.names.size > MAX_LINES_SHOWN) "; …" else "",
    )
    ImportWarning.CardDataUnavailable -> stringResource(R.string.import_warning_card_data)
}

private const val MAX_LINES_SHOWN = 5

@Preview(showBackground = true)
@Composable
private fun ImportDeckPreview() {
    ComboBreakerTheme {
        ImportDeckContent(
            state = ImportDeckUiState(mode = ImportInputKind.TEXT, text = "4 Lightning Bolt", name = "Burn"),
            onNavigateBack = {}, onModeChange = {}, onLinkChange = {}, onTextChange = {},
            onNameChange = {}, onFormatChange = {}, onSubmit = {}, onResultAcknowledged = {},
        )
    }
}
