package ru.nyxsed.combobreaker.feature.matchups.bulk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ErrorState
import ru.nyxsed.combobreaker.core.designsystem.component.LoadingState
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.ApiTargetCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Choice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.FieldLabel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.labelRes
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.SendDialog

object BulkPlansTestTags {
    const val INSTRUCTIONS = "bulk_instructions"
    const val SEND = "bulk_send"
    fun knowledge(mode: KnowledgeMode) = "bulk_knowledge_$mode"
}

@Composable
fun BulkPlansScreen(
    onNavigateBack: () -> Unit,
    onOpenAiSettings: () -> Unit,
    viewModel: BulkPlansViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isStarted) {
        if (state.isStarted) onNavigateBack()
    }
    ScreenScaffold(title = stringResource(R.string.bulk_title), onNavigateBack = onNavigateBack) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            state.isLoading -> LoadingState(modifier)
            state.error != null && state.opponents.isEmpty() ->
                ErrorState(stringResource(state.error!!.messageRes()), modifier, viewModel::onRetry)
            else -> Form(state, modifier, viewModel, onOpenAiSettings)
        }
    }
    state.sendRequest?.let { request ->
        SendDialog(
            request = request,
            target = state.apiTarget,
            onConfirm = viewModel::onSendConfirm,
            onDismiss = viewModel::onSendDismiss,
        )
    }
}

@Composable
private fun Form(
    state: BulkPlansUiState,
    modifier: Modifier,
    viewModel: BulkPlansViewModel,
    onOpenAiSettings: () -> Unit,
) {
    // The field keeps its own text so that typing never waits for the state round trip.
    var instructions by remember { mutableStateOf(state.instructions) }
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(
            stringResource(R.string.bulk_intro, state.opponents.size),
            style = MaterialTheme.typography.bodyMedium,
        )
        state.opponents.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
        ThemedTextField(
            value = instructions,
            onValueChange = {
                instructions = it
                viewModel.onInstructionsChange(it)
            },
            label = { Text(stringResource(R.string.ai_instructions)) },
            minLines = 2,
            maxLines = 8,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(BulkPlansTestTags.INSTRUCTIONS),
        )
        FieldLabel(stringResource(R.string.ai_knowledge))
        Choice(
            options = KnowledgeMode.entries,
            selected = state.knowledgeMode,
            label = { stringResource(it.labelRes()) },
            onSelected = viewModel::onKnowledgeChange,
            testTag = { BulkPlansTestTags.knowledge(it) },
        )
        if (state.knowledgeMode == KnowledgeMode.WEB_RESEARCH) {
            Text(stringResource(R.string.ai_web_notice), style = MaterialTheme.typography.bodySmall)
        }
        ApiTargetCard(state.apiTarget, onOpenSettings = onOpenAiSettings)
        state.error?.let {
            Text(
                stringResource(it.messageRes()),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        PrimaryButton(
            onClick = viewModel::onSendRequest,
            enabled = state.apiTarget.isReady && !state.isPreparing,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(BulkPlansTestTags.SEND),
        ) {
            if (state.isPreparing) {
                CircularProgressIndicator(modifier = Modifier.padding(Spacing.xs), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.bulk_send, state.opponents.size))
            }
        }
    }
}
