package ru.nyxsed.combobreaker.feature.deckcoach.presentation.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.generationFailureText
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.NoticeBanner
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedCheckbox
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RequestedSideboards
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachWarning
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.CoachCards
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.coachErrorText
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.coachReport
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.coachWarningText
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.rejectedItemText
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachGenerationUiState
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachQuestion
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.CoachStep
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel.DeckCoachGenerationViewModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Choice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.FieldLabel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.labelRes
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.parseErrorText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.requestCostText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.ApiExchangeStep
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AssistantTestTags
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.ExchangeStep
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.FormTextField
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.InteractionChoice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.SendDialog
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.SendRequest

object DeckCoachTestTags {
    const val SIDEBOARDS_HINT = "coach_sideboards_hint"
    const val FORM = "coach_form"
    const val USE_NOTES = "coach_use_notes"
    const val SUBMIT = "coach_submit"
    const val PREVIEW = "coach_preview"
    const val ERRORS = "coach_errors"
    const val REJECTED = "coach_rejected"
    const val VERIFYING = "coach_verifying"
    const val VERIFY_RETRY = "coach_verify_retry"
    const val SAVE = "coach_save"
    const val SAVED = "coach_saved_notice"
    const val DONE = "coach_done"
    const val DISCARD = "coach_discard"
    const val QUESTION_CONFIRM = "coach_question_confirm"
}

/**
 * A new general analysis of one deck: what to ask for, the exchange with an AI and the preview.
 * Nothing is saved without the user's confirmation.
 */
@Composable
fun DeckCoachScreen(
    onClose: () -> Unit,
    onOpenAiSettings: () -> Unit,
    viewModel: DeckCoachGenerationViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isClosed) {
        if (state.isClosed) onClose()
    }
    BackHandler(enabled = !state.isClosed, onBack = viewModel::onBack)

    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.onErrorShown()
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.coach_title),
        onNavigateBack = viewModel::onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = { if (state.session.step == CoachStep.PREVIEW) PreviewBar(state, viewModel) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.deck, modifier = modifier, onRetry = viewModel::onRetry) { snapshot ->
            val session = state.session
            when (session.step) {
                CoachStep.FORM -> CoachForm(snapshot, state, viewModel, onOpenAiSettings, modifier)
                CoachStep.EXCHANGE -> if (session.interaction == AIInteractionMode.API) {
                    ApiExchangeStep(
                        title = stringResource(R.string.coach_analysis_title),
                        interaction = session.interaction,
                        target = state.apiTarget,
                        isRunning = state.isGenerating,
                        failureText = state.failure?.let { generationFailureText(it) },
                        onInteractionChange = viewModel::onInteractionChange,
                        onOpenSettings = onOpenAiSettings,
                        onGenerate = viewModel::onGenerateRequest,
                        onCancel = viewModel::onCancelGeneration,
                        modifier = modifier,
                    )
                } else {
                    state.prompt?.let { prompt ->
                        Column(modifier) {
                            // The way back to an API after choosing the manual mode, and the reverse.
                            Column(Modifier.padding(horizontal = Spacing.m)) {
                                InteractionChoice(
                                    interaction = session.interaction,
                                    target = state.apiTarget,
                                    onChange = viewModel::onInteractionChange,
                                    onOpenSettings = onOpenAiSettings,
                                )
                            }
                            ExchangeStep(
                                title = stringResource(R.string.coach_analysis_title),
                                key = "deck_analysis",
                                prompt = prompt,
                                problemText = state.importError?.let { parseErrorText(it) },
                                onImport = viewModel::onImport,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                CoachStep.PREVIEW -> {
                    LaunchedEffect(Unit) { viewModel.onPreviewShown() }
                    Preview(state, snapshot, viewModel, modifier)
                }
            }
        }
    }

    state.question?.let { question ->
        QuestionDialog(
            question = question,
            onConfirm = viewModel::onQuestionConfirm,
            onDismiss = viewModel::onQuestionDismiss,
        )
    }
    if (state.isConfirmingSend) {
        val sendsNotes = state.session.parameters.includeUserNotes && !state.userNotes.isNullOrBlank()
        SendDialog(
            request = SendRequest(
                // One request: the dialog counts the ids.
                listOf(0),
                state.session.parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH,
                state.costEstimate,
            ),
            target = state.apiTarget,
            onConfirm = viewModel::onSendConfirm,
            onDismiss = viewModel::onSendDismiss,
            dataText = listOfNotNull(
                stringResource(if (sendsNotes) R.string.coach_send_data_notes else R.string.coach_send_data),
                stringResource(R.string.ai_send_data_meta).takeIf { state.sendsLocalMeta },
            ).joinToString(" "),
        )
    }
}

@Composable
private fun CoachForm(
    snapshot: DeckSnapshot,
    state: CoachGenerationUiState,
    viewModel: DeckCoachGenerationViewModel,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier,
) {
    val parameters = state.session.parameters
    val isApi = state.session.interaction == AIInteractionMode.API
    val isWeb = parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH
    Column(
        modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.m)
            .testTag(DeckCoachTestTags.FORM),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(
            snapshot.deckName,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Text(
            stringResource(
                R.string.coach_deck_summary,
                stringResource(snapshot.format.labelRes()),
                snapshot.cardsOf(SnapshotSection.MAINBOARD).sumOf { it.quantity },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(stringResource(R.string.coach_form_hint), style = MaterialTheme.typography.bodyMedium)
        val sideboards = RequestedSideboards.of(snapshot.format, !state.localMeta.isNullOrBlank())
        if (sideboards.open) {
            Text(
                stringResource(
                    if (sideboards.local) R.string.coach_form_sideboards_both else R.string.coach_form_sideboards_open,
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(DeckCoachTestTags.SIDEBOARDS_HINT),
            )
        }
        val sent = snapshot.cards.filter { it.section != SnapshotSection.SIDEBOARD }
        val withoutData = sent.count { it.typeLine == null && it.oracleText == null }
        if (withoutData > 0) {
            NoticeBanner(stringResource(R.string.ai_cards_without_data, withoutData, sent.size))
        }
        FormTextField(
            value = parameters.additionalInstructions,
            onValueChange = { value -> viewModel.onParametersChange { it.copy(additionalInstructions = value) } },
            label = stringResource(R.string.ai_instructions),
            tag = AssistantTestTags.INSTRUCTIONS,
        )
        if (!state.userNotes.isNullOrBlank()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = parameters.includeUserNotes,
                        role = Role.Checkbox,
                        onValueChange = { value -> viewModel.onParametersChange { it.copy(includeUserNotes = value) } },
                    )
                    .testTag(DeckCoachTestTags.USE_NOTES),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThemedCheckbox(checked = parameters.includeUserNotes, onCheckedChange = null)
                Text(stringResource(R.string.coach_use_notes), style = MaterialTheme.typography.bodyMedium)
            }
        }
        FieldLabel(stringResource(R.string.ai_knowledge))
        Choice(
            options = KnowledgeMode.entries,
            selected = parameters.knowledgeMode,
            label = { stringResource(it.labelRes()) },
            onSelected = { value -> viewModel.onParametersChange { it.copy(knowledgeMode = value) } },
            testTag = { AssistantTestTags.knowledge(it) },
        )
        if (isWeb) Text(stringResource(R.string.ai_web_notice), style = MaterialTheme.typography.bodySmall)
        InteractionChoice(
            interaction = state.session.interaction,
            target = state.apiTarget,
            onChange = viewModel::onInteractionChange,
            onOpenSettings = onOpenAiSettings,
        )
        if (isApi && isWeb && state.apiTarget.isReady) {
            if (!state.apiTarget.canSearchWeb) {
                NoticeBanner(stringResource(R.string.ai_api_web_unavailable), isError = true)
            } else if (state.apiTarget.isWebSupportUnknown) {
                NoticeBanner(stringResource(R.string.ai_api_web_unknown))
            }
        }
        PrimaryButton(
            onClick = viewModel::onFormSubmit,
            // The API mode cannot search unless the settings and the model allow it.
            enabled = !isApi || (state.apiTarget.isReady && (!isWeb || state.apiTarget.canSearchWeb)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(DeckCoachTestTags.SUBMIT),
        ) { Text(stringResource(R.string.ai_continue)) }
    }
}

/** What the checks found, then the analysis as it would be saved. */
@Composable
private fun Preview(
    state: CoachGenerationUiState,
    snapshot: DeckSnapshot,
    viewModel: DeckCoachGenerationViewModel,
    modifier: Modifier,
) {
    val validation = state.validation ?: return
    LazyColumn(
        modifier.testTag(DeckCoachTestTags.PREVIEW),
        contentPadding = PaddingValues(bottom = Spacing.l),
    ) {
        item(key = "checks") {
            Column(
                Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(stringResource(R.string.coach_preview_hint), style = MaterialTheme.typography.bodyMedium)
                state.session.response?.answer?.cost?.let {
                    Text(
                        requestCostText(it, state.apiTarget.costDisplay),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag(AssistantTestTags.COST),
                    )
                }
                if (validation.errors.isNotEmpty()) {
                    NoticeBanner(
                        validation.errors.map { coachErrorText(it) }.joinToString("\n"),
                        Modifier.testTag(DeckCoachTestTags.ERRORS),
                        isError = true,
                    )
                }
                validation.warnings.forEach { NoticeBanner(coachWarningText(it)) }
                if (state.isVerifying) {
                    Column(Modifier.testTag(DeckCoachTestTags.VERIFYING)) {
                        Text(stringResource(R.string.coach_verifying), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                } else if (validation.warnings.any { it is CoachWarning.UnverifiedCards }) {
                    SecondaryButton(
                        onClick = viewModel::onVerifyRetry,
                        modifier = Modifier.testTag(DeckCoachTestTags.VERIFY_RETRY),
                    ) { Text(stringResource(R.string.coach_verify_retry)) }
                }
            }
        }
        if (validation.rejected.isNotEmpty()) {
            item(key = "rejected") {
                Column(Modifier.testTag(DeckCoachTestTags.REJECTED)) {
                    SectionHeader(stringResource(R.string.coach_rejected, validation.rejected.size))
                    validation.rejected.forEach {
                        Text(
                            "• " + rejectedItemText(it),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = Spacing.m),
                        )
                    }
                }
            }
        }
        validation.report?.takeIf { validation.errors.isEmpty() }?.let { coachReport(it, CoachCards(snapshot)) }
    }
}

@Composable
private fun PreviewBar(state: CoachGenerationUiState, viewModel: DeckCoachGenerationViewModel) {
    if (state.isSaved) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text(
                stringResource(R.string.coach_saved),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(DeckCoachTestTags.SAVED),
            )
            PrimaryButton(
                onClick = viewModel::onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(DeckCoachTestTags.DONE),
            ) { Text(stringResource(R.string.coach_done)) }
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        SecondaryButton(
            onClick = viewModel::onDiscardRequest,
            enabled = !state.isSaving,
            modifier = Modifier.testTag(DeckCoachTestTags.DISCARD),
        ) { Text(stringResource(R.string.ai_discard)) }
        PrimaryButton(
            onClick = viewModel::onSave,
            enabled = state.canSave,
            modifier = Modifier
                .weight(1f)
                .testTag(DeckCoachTestTags.SAVE),
        ) { Text(stringResource(R.string.coach_save)) }
    }
}

@Composable
private fun QuestionDialog(question: CoachQuestion, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val (title, message, confirm) = when (question) {
        CoachQuestion.EXIT ->
            Triple(R.string.coach_question_exit_title, R.string.ai_question_exit, R.string.ai_question_exit_confirm)
        CoachQuestion.DISCARD ->
            Triple(R.string.ai_discard, R.string.coach_question_discard, R.string.ai_discard)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = {
            TertiaryButton(onClick = onConfirm, modifier = Modifier.testTag(DeckCoachTestTags.QUESTION_CONFIRM)) {
                Text(stringResource(confirm))
            }
        },
        dismissButton = { TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
