package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTarget
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.ApiTargetCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.ApiTargetLines
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Choice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.FieldLabel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Notice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.costEstimateText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.SendRequest

/** Manual or API, and for the API where the requests would go. */
@Composable
internal fun InteractionChoice(
    interaction: AIInteractionMode,
    target: ApiTarget,
    onChange: (AIInteractionMode) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        FieldLabel(stringResource(R.string.ai_interaction))
        Choice(
            options = AIInteractionMode.entries.sortedBy { it != AIInteractionMode.MANUAL },
            selected = interaction,
            label = {
                stringResource(
                    if (it == AIInteractionMode.MANUAL) R.string.ai_interaction_manual else R.string.ai_interaction_api,
                )
            },
            onSelected = onChange,
            testTag = { AssistantTestTags.interaction(it) },
        )
        if (interaction == AIInteractionMode.API) ApiTargetCard(target, onOpenSettings)
    }
}

/**
 * The exchange step of the API mode. A request is sent only by the button and the confirmation
 * after it; a failed one is not repeated by itself.
 *
 * @param failureText why the last request gave no result.
 */
@Composable
internal fun ApiExchangeStep(
    title: String,
    interaction: AIInteractionMode,
    target: ApiTarget,
    isRunning: Boolean,
    failureText: String?,
    onInteractionChange: (AIInteractionMode) -> Unit,
    onOpenSettings: () -> Unit,
    onGenerate: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier,
    /** What happens to the result if the screen is left. */
    backgroundHint: String = stringResource(R.string.ai_background_hint),
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (isRunning) {
            LinearProgressIndicator(
                Modifier
                    .fillMaxWidth()
                    .testTag(AssistantTestTags.GENERATING),
            )
            ApiTargetLines(target)
            Text(stringResource(R.string.ai_api_waiting), style = MaterialTheme.typography.bodyMedium)
            Text(backgroundHint, style = MaterialTheme.typography.bodyMedium)
            SecondaryButton(onClick = onCancel, modifier = Modifier.testTag(AssistantTestTags.CANCEL_GENERATION)) {
                Text(stringResource(R.string.ai_api_stop))
            }
        } else {
            InteractionChoice(interaction, target, onInteractionChange, onOpenSettings)
            if (failureText != null) {
                Notice(
                    failureText,
                    Modifier.testTag(AssistantTestTags.GENERATION_ERROR),
                    isError = true,
                )
            }
            PrimaryButton(
                onClick = onGenerate,
                enabled = target.isReady,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AssistantTestTags.GENERATE),
            ) { Text(stringResource(if (failureText == null) R.string.ai_api_send else R.string.action_retry)) }
        }
    }
}

/** The controls over the plans of a batch in the API mode. */
@Composable
internal fun BatchApiControls(
    waiting: Int,
    running: Int,
    onGenerateAll: () -> Unit,
    onCancel: () -> Unit,
    isReady: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        PrimaryButton(
            onClick = onGenerateAll,
            enabled = isReady && waiting > 0,
            modifier = Modifier.testTag(AssistantTestTags.GENERATE_ALL),
        ) { Text(stringResource(R.string.ai_api_send_all, waiting)) }
        if (running > 0) {
            SecondaryButton(onClick = onCancel, modifier = Modifier.testTag(AssistantTestTags.CANCEL_GENERATION)) {
                Text(stringResource(R.string.ai_api_stop))
            }
        }
    }
}

@Composable
internal fun SendDialog(
    request: SendRequest,
    target: ApiTarget,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** What of the user's data the requests carry. */
    dataText: String = stringResource(R.string.ai_send_data),
) {
    val askToNotify = rememberNotificationPermissionRequest()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(pluralStringResource(R.plurals.ai_send_title, request.ids.size, request.ids.size))
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                ApiTargetLines(target)
                if (request.webSearch) {
                    val isDeepSeek = target.provider == AIProviderType.DEEPSEEK
                    Text(
                        stringResource(if (isDeepSeek) R.string.ai_send_web_deepseek else R.string.ai_send_web),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(dataText, style = MaterialTheme.typography.bodyMedium)
                Text(
                    costEstimateText(request.estimate, target.costDisplay, request.webSearch, target.provider),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(AssistantTestTags.COST_ESTIMATE),
                )
                Notice(stringResource(R.string.ai_cost_warning))
            }
        },
        confirmButton = {
            TertiaryButton(
                onClick = {
                    // The request does not wait for the answer: without it only the notice is missing.
                    askToNotify()
                    onConfirm()
                },
                enabled = target.isReady,
                modifier = Modifier.testTag(AssistantTestTags.SEND_CONFIRM),
            ) { Text(stringResource(R.string.ai_send)) }
        },
        dismissButton = { TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * Asks for the permission to tell about a finished request, where the system has one and it is not
 * given yet. The system stops showing its question once the user has refused it.
 */
@Composable
private fun rememberNotificationPermissionRequest(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
