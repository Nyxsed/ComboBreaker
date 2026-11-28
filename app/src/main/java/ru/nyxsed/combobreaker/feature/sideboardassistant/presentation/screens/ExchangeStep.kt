package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Notice
import ru.nyxsed.combobreaker.core.ui.clipboardText
import ru.nyxsed.combobreaker.core.ui.copyToClipboard

/**
 * The manual mode: the prompt goes to any AI chat as two messages (the task, then the answer schema),
 * and its answer comes back.
 *
 * @param title what is asked about.
 * @param key tells the requests apart, so each has its own answer field.
 */
@Composable
internal fun ExchangeStep(
    title: String,
    key: String,
    prompt: Prompt,
    problemText: String?,
    onImport: (String) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    var answer by rememberSaveable(key) { mutableStateOf("") }
    var isPreviewing by rememberSaveable(key) { mutableStateOf(false) }
    var copied by remember(key) { mutableStateOf<Int?>(null) }

    Column(
        modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.ai_manual_steps), style = MaterialTheme.typography.bodyMedium)
        // The two messages in the order they are sent; all buttons have the same full width.
        PrimaryButton(
            onClick = {
                context.copyToClipboard("prompt", prompt.taskMessage)
                copied = R.string.ai_prompt_copied
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AssistantTestTags.COPY_PROMPT),
        ) { Text(stringResource(R.string.ai_copy_prompt)) }
        PrimaryButton(
            onClick = {
                context.copyToClipboard("schema", prompt.schemaMessage)
                copied = R.string.ai_schema_copied
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AssistantTestTags.COPY_SCHEMA),
        ) { Text(stringResource(R.string.ai_copy_schema)) }
        SecondaryButton(
            onClick = { isPreviewing = true },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AssistantTestTags.PREVIEW_PROMPT),
        ) { Text(stringResource(R.string.ai_preview_prompt)) }
        copied?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        ThemedTextField(
            value = answer,
            onValueChange = { answer = it },
            label = { Text(stringResource(R.string.ai_response_field)) },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 320.dp)
                .testTag(AssistantTestTags.RESPONSE),
        )
        SecondaryButton(
            onClick = { context.clipboardText()?.let { answer = it } },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.ai_paste))
        }
        PrimaryButton(
            onClick = { onImport(answer) },
            enabled = answer.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AssistantTestTags.IMPORT),
        ) { Text(stringResource(R.string.ai_import)) }
        if (problemText != null) {
            Notice(problemText, Modifier.testTag(AssistantTestTags.IMPORT_ERROR), isError = true)
        }
    }

    if (isPreviewing) {
        AlertDialog(
            onDismissRequest = { isPreviewing = false },
            title = { Text(stringResource(R.string.ai_preview_prompt)) },
            text = {
                SelectionContainer {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .testTag(AssistantTestTags.PROMPT_TEXT),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s),
                    ) {
                        Text(
                            stringResource(R.string.ai_preview_first_message),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(prompt.taskMessage, style = MaterialTheme.typography.bodySmall)
                        Text(
                            stringResource(R.string.ai_preview_second_message),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(prompt.schemaMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TertiaryButton(onClick = { isPreviewing = false }) { Text(stringResource(R.string.ai_close)) }
            },
        )
    }
}
