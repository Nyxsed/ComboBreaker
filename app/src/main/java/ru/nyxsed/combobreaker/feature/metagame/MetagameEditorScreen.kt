package ru.nyxsed.combobreaker.feature.metagame

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.clipboardText
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes

object MetagameEditorTestTags {
    const val TEXT = "metagame_text"
    const val PASTE = "metagame_paste"
    const val SAVE = "metagame_save"
}

@Composable
fun MetagameEditorScreen(onClose: () -> Unit, viewModel: MetagameEditorViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isFinished) {
        if (state.isFinished) onClose()
    }
    // The system back button must not silently drop unsaved changes.
    val draft = (state.content as? UiState.Success)?.data
    val isDirty = draft?.isDirty == true
    BackHandler(enabled = isDirty, onBack = viewModel::onBack)

    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.onErrorShown()
        }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val emptyClipboard = stringResource(R.string.metagame_clipboard_empty)

    ScreenScaffold(
        title = stringResource(R.string.metagame_editor_title, stringResource(state.format.labelRes())),
        onNavigateBack = viewModel::onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.content, modifier = modifier, onRetry = viewModel::onRetry) { content ->
            Column(
                modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                SecondaryButton(
                    onClick = {
                        val text = context.clipboardText()
                        if (text != null) {
                            viewModel.onPaste(text)
                        } else {
                            scope.launch { snackbarHostState.showSnackbar(emptyClipboard) }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MetagameEditorTestTags.PASTE),
                ) { Text(stringResource(R.string.metagame_paste)) }
                PrimaryButton(
                    onClick = viewModel::onSave,
                    enabled = content.isDirty && !state.isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MetagameEditorTestTags.SAVE),
                ) { Text(stringResource(R.string.action_save)) }
                if (content.saved.isNotEmpty() && content.text.isBlank()) {
                    Text(stringResource(R.string.metagame_will_be_removed), style = MaterialTheme.typography.bodySmall)
                }
                // Below the buttons: a long text would push them off the screen.
                ThemedTextField(
                    value = content.text,
                    onValueChange = viewModel::onTextChange,
                    label = { Text(stringResource(R.string.metagame_field)) },
                    placeholder = { Text(stringResource(R.string.metagame_field_hint)) },
                    minLines = 10,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MetagameEditorTestTags.TEXT),
                )
            }
        }
    }

    if (state.isConfirmingDiscard) {
        AlertDialog(
            onDismissRequest = viewModel::onDiscardDismiss,
            title = { Text(stringResource(R.string.matchup_editor_discard_title)) },
            text = { Text(stringResource(R.string.metagame_discard_message)) },
            confirmButton = {
                DestructiveButton(onClick = viewModel::onDiscardConfirm) {
                    Text(stringResource(R.string.matchup_editor_discard_confirm))
                }
            },
            dismissButton = {
                TertiaryButton(
                    onClick = viewModel::onDiscardDismiss,
                ) { Text(stringResource(R.string.matchup_editor_keep_editing)) }
            },
        )
    }
}
