package ru.nyxsed.combobreaker.feature.decks.importdeck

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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ErrorState
import ru.nyxsed.combobreaker.core.designsystem.component.LoadingState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes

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
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Without warnings there is nothing to show: continue right away.
    LaunchedEffect(state.result) {
        val result = state.result
        if (result != null && result.warnings.isEmpty()) onFinished(result.deckId, state.isUpdate)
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
            else -> ImportForm(state, modifier, onModeChange, onLinkChange, onTextChange, onNameChange, onFormatChange, onSubmit)
        }
    }

    val result = state.result
    if (result != null && result.warnings.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { onResultAcknowledged(result) },
            title = { Text(stringResource(R.string.import_done_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    result.warnings.forEach { Text("• " + warningText(it)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { onResultAcknowledged(result) }) { Text(stringResource(R.string.import_done_open)) }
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
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (!state.isUpdate) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val modes = ImportInputKind.entries
                modes.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { onModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                        enabled = !state.isImporting,
                    ) {
                        Text(stringResource(if (mode == ImportInputKind.LINK) R.string.import_mode_link else R.string.import_mode_text))
                    }
                }
            }
        } else {
            InfoCard(stringResource(R.string.import_update_info))
        }

        when (state.mode) {
            ImportInputKind.LINK -> {
                OutlinedTextField(
                    value = state.link,
                    onValueChange = onLinkChange,
                    label = { Text(stringResource(R.string.import_link_label)) },
                    placeholder = { Text("https://moxfield.com/decks/…") },
                    singleLine = true,
                    enabled = !state.isImporting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(ImportDeckTestTags.LINK),
                )
                InfoCard(stringResource(R.string.import_link_info))
            }
            ImportInputKind.TEXT -> {
                OutlinedTextField(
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
                InfoCard(stringResource(R.string.import_text_info))
            }
        }

        // A link source (Moxfield) provides name and format itself.
        if (state.mode == ImportInputKind.TEXT) {
            OutlinedTextField(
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

            FormatDropdown(state.format, enabled = !state.isImporting, onFormatChange = onFormatChange)
        }

        state.error?.let { error ->
            Text(
                stringResource(error.messageRes()),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(ImportDeckTestTags.ERROR),
            )
        }

        Button(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormatDropdown(format: DeckFormat, enabled: Boolean, onFormatChange: (DeckFormat) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (enabled) expanded = it }) {
        OutlinedTextField(
            value = stringResource(format.labelRes()),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(stringResource(R.string.import_format_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DeckFormat.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes())) },
                    onClick = {
                        onFormatChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun InfoCard(text: String) {
    OutlinedCard(Modifier.fillMaxWidth()) {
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
