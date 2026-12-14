package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.playOrderCounts
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidatePriority
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestCost
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Notice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.generationFailureText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.parseErrorText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.planErrorText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.requestCostText
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTarget
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantQuestion
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantStep
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AssistantUiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.Generations
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.ImportProblem
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.PlanStatus
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.SideboardAssistantViewModel

object AssistantTestTags {
    const val FORM = "ai_form"
    const val MENU = "ai_menu"
    const val METAGAME = "ai_metagame"
    const val OPPONENT = "ai_opponent"
    const val OPPONENT_LIST = "ai_opponent_list"
    const val INSTRUCTIONS = "ai_instructions"
    const val SUBMIT = "ai_submit"
    const val COPY_PROMPT = "ai_copy_prompt"
    const val PREVIEW_PROMPT = "ai_preview_prompt"
    const val PROMPT_TEXT = "ai_prompt_text"
    const val COPY_SCHEMA = "ai_copy_schema"
    const val RESPONSE = "ai_response"
    const val IMPORT = "ai_import"
    const val IMPORT_ERROR = "ai_import_error"
    const val CANDIDATES = "ai_candidates"
    const val PREPARED = "ai_candidates_prepared"
    const val ADD_CANDIDATE = "ai_add_candidate"
    const val CONFIRM_CANDIDATES = "ai_confirm_candidates"
    const val DIALOG_NAME = "ai_dialog_name"
    const val DIALOG_CONFIRM = "ai_dialog_confirm"
    const val BATCH = "ai_batch"
    const val PROGRESS = "ai_progress"
    const val PREVIEW = "ai_preview"
    const val VALIDATION_ERROR = "ai_validation_error"
    const val SAVE = "ai_save"
    const val SAVED = "ai_saved"
    const val EDIT = "ai_edit"
    const val REGENERATE = "ai_regenerate"
    const val DISCARD = "ai_discard"
    const val QUESTION_CONFIRM = "ai_question_confirm"
    const val GENERATE = "ai_generate"
    const val GENERATE_ALL = "ai_generate_all"
    const val GENERATING = "ai_generating"
    const val CANCEL_GENERATION = "ai_cancel_generation"
    const val GENERATION_ERROR = "ai_generation_error"
    const val SEND_CONFIRM = "ai_send_confirm"
    const val COST_ESTIMATE = "ai_cost_estimate"
    const val COST = "ai_cost"
    const val SEARCH_MISSING = "ai_search_missing"
    const val FRESHNESS = "ai_freshness"
    const val SELECT_SHOWN = "ai_select_shown"
    fun filter(priority: CandidatePriority?) = "ai_filter_${priority ?: "ALL"}"
    fun interaction(interaction: AIInteractionMode) = "ai_interaction_$interaction"
    fun retry(name: String) = "ai_retry_$name"
    const val DUPLICATE_CREATE = "ai_duplicate_create"
    fun duplicateUpdate(matchupId: Long) = "ai_duplicate_update_$matchupId"
    fun mode(mode: SideboardAssistantMode) = "ai_mode_$mode"
    fun knowledge(mode: KnowledgeMode) = "ai_knowledge_$mode"
    fun candidate(name: String) = "ai_candidate_$name"
    fun plan(name: String) = "ai_plan_$name"
    fun change(order: PlayOrder, isIn: Boolean, cardName: String) = "ai_change_${order}_${isIn}_$cardName"
    fun order(order: PlayOrder) = "ai_order_$order"
}

/**
 * The AI Sideboard Assistant of one deck, step by step. Nothing is saved without the user's
 * confirmation, and saved plans are ordinary matchups.
 *
 * @param onOpenEditor opens the ordinary matchup editor, see `EditorRequest`.
 */
@Composable
fun SideboardAssistantScreen(
    onClose: () -> Unit,
    onOpenEditor: (deckId: Long, matchupId: Long?, draftToken: String?) -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenMetagame: () -> Unit,
    viewModel: SideboardAssistantViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isClosed) {
        if (state.isClosed) onClose()
    }
    LaunchedEffect(state.editorRequest) {
        state.editorRequest?.let { request ->
            viewModel.onEditorOpened()
            onOpenEditor(viewModel.deckId, request.matchupId, request.draftToken)
        }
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
        title = stringResource(R.string.ai_title),
        onNavigateBack = viewModel::onBack,
        actions = { AssistantMenu(onOpenMetagame) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.deck, modifier = modifier, onRetry = viewModel::onRetry) { snapshot ->
            AssistantStepContent(state, snapshot, viewModel, onOpenAiSettings, modifier)
        }
    }

    state.question?.let { question ->
        QuestionDialog(
            question = question,
            emptyMatchups = state.emptyOnLeave.size,
            onConfirm = viewModel::onQuestionConfirm,
            onDismiss = viewModel::onQuestionDismiss,
        )
    }
    DuplicateDialog(state, viewModel)
    state.sendRequest?.let { request ->
        // The comments and the current plan are named only when the requests carry them.
        val isRevision = state.session.plans.any { it.id in request.ids && it.parameters.revision != null }
        // Only discovery sends the metagame and the names of the matchups.
        val isDiscovery = Generations.DISCOVERY in request.ids
        val sendsMeta = isDiscovery && state.localMeta != null &&
            state.session.discoveryParameters?.includeLocalMeta == true
        val data = stringResource(if (isRevision) R.string.ai_revision_send_data else R.string.ai_send_data)
        val metaData = stringResource(R.string.ai_send_data_meta)
        val preparedData = stringResource(R.string.ai_send_data_prepared)
        SendDialog(
            request,
            state.apiTarget,
            viewModel::onSendConfirm,
            viewModel::onSendDismiss,
            dataText = listOfNotNull(
                data,
                metaData.takeIf { sendsMeta },
                preparedData.takeIf { isDiscovery && state.preparedOpponents.isNotEmpty() },
            ).joinToString(" "),
        )
    }
}

/** The options of the assistant itself; the plans are made below. */
@Composable
private fun AssistantMenu(onOpenMetagame: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ThemedIconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag(AssistantTestTags.MENU),
        ) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.metagame_title)) },
                onClick = {
                    expanded = false
                    onOpenMetagame()
                },
                modifier = Modifier.testTag(AssistantTestTags.METAGAME),
            )
        }
    }
}

@Composable
private fun AssistantStepContent(
    state: AssistantUiState,
    snapshot: ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot,
    viewModel: SideboardAssistantViewModel,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier,
) {
    val session = state.session
    val isApi = session.interaction == AIInteractionMode.API
    when (session.step) {
        AssistantStep.MODE -> ModeStep(viewModel::onModeChosen, modifier)
        AssistantStep.FORM -> FormStep(
            snapshot = snapshot,
            form = session.form,
            hasLocalMeta = state.localMeta != null,
            onFormChange = viewModel::onFormChange,
            onSubmit = viewModel::onFormSubmit,
            modifier = modifier,
            // The API mode cannot search unless the settings and the model allow it.
            canSubmit = !isApi || (
                state.apiTarget.isReady &&
                    (session.form.knowledgeMode != KnowledgeMode.WEB_RESEARCH || state.apiTarget.canSearchWeb)
                ),
            generationOptions = {
                InteractionChoice(
                    interaction = session.interaction,
                    target = state.apiTarget,
                    onChange = viewModel::onInteractionChange,
                    onOpenSettings = onOpenAiSettings,
                )
                if (isApi && session.form.knowledgeMode == KnowledgeMode.WEB_RESEARCH && state.apiTarget.isReady) {
                    if (!state.apiTarget.canSearchWeb) {
                        Notice(stringResource(R.string.ai_api_web_unavailable), isError = true)
                    } else if (state.apiTarget.isWebSupportUnknown) {
                        Notice(stringResource(R.string.ai_api_web_unknown))
                    }
                }
            },
        )
        AssistantStep.DISCOVERY_EXCHANGE, AssistantStep.PLAN_EXCHANGE -> {
            val plan = state.openPlan.takeIf { session.step == AssistantStep.PLAN_EXCHANGE }
            val title = plan?.item?.parameters?.opponentName ?: stringResource(R.string.ai_mode_discovery)
            val discovery = Generations.DISCOVERY
            val isRunning = if (plan == null) {
                discovery in state.generations.running
            } else {
                plan.status == PlanStatus.GENERATING
            }
            val failure = if (plan == null) state.generations.failures[discovery] else plan.failure
            if (isApi || isRunning) {
                ApiExchangeStep(
                    title = title,
                    interaction = session.interaction,
                    target = state.apiTarget,
                    isRunning = isRunning,
                    failureText = failure?.let { generationFailureText(it) },
                    onInteractionChange = viewModel::onInteractionChange,
                    onOpenSettings = onOpenAiSettings,
                    onGenerate = viewModel::onGenerateRequest,
                    onCancel = viewModel::onCancelGeneration,
                    modifier = modifier,
                    backgroundHint = stringResource(
                        if (plan == null) R.string.ai_background_discovery_hint else R.string.ai_background_hint,
                    ),
                )
            } else {
                state.prompt?.let { prompt ->
                    Column(modifier) {
                        InteractionChoice(
                            interaction = session.interaction,
                            target = state.apiTarget,
                            onChange = viewModel::onInteractionChange,
                            onOpenSettings = onOpenAiSettings,
                            modifier = Modifier.padding(horizontal = Spacing.m),
                        )
                        ExchangeStep(
                            title = title,
                            key = "exchange_${session.step}_${plan?.item?.id}",
                            prompt = prompt,
                            problemText = state.importProblem?.let { importProblemText(it) },
                            onImport = viewModel::onImport,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        AssistantStep.CANDIDATES -> Column(modifier) {
            ActualCost(session.discoverySummary?.cost, state.apiTarget)
            CandidatesStep(
                session = session,
                candidates = state.candidates,
                actions = CandidateActions(
                    onToggle = viewModel::onCandidateToggle,
                    onRename = viewModel::onCandidateRename,
                    onRemove = viewModel::onCandidateRemove,
                    onAdd = viewModel::onCandidateAdd,
                    onConfirm = viewModel::onCandidatesConfirm,
                    isPrepared = viewModel::isPrepared,
                ),
                modifier = Modifier.weight(1f),
            )
        }
        AssistantStep.BATCH -> BatchStep(
            plans = state.plans,
            onOpen = viewModel::onPlanOpen,
            modifier = modifier,
            generationControls = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    InteractionChoice(
                        interaction = session.interaction,
                        target = state.apiTarget,
                        onChange = viewModel::onInteractionChange,
                        onOpenSettings = onOpenAiSettings,
                    )
                    if (isApi || state.generations.running.isNotEmpty()) {
                        BatchApiControls(
                            waiting = state.plans.count {
                                it.status == PlanStatus.AWAITING_ANSWER || it.status == PlanStatus.FAILED
                            },
                            running = state.generations.running.size,
                            onGenerateAll = viewModel::onGenerateAllRequest,
                            onCancel = viewModel::onCancelGeneration,
                            isReady = state.apiTarget.isReady,
                        )
                    }
                }
            },
            itemAction = { plan ->
                plan.failure?.let { Notice(generationFailureText(it), isError = true) }
                plan.item.response?.cost?.let {
                    Text(
                        requestCostText(it, state.apiTarget.costDisplay),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (isApi && plan.status == PlanStatus.FAILED) {
                    TertiaryButton(
                        onClick = { viewModel.onGeneratePlanRequest(plan.item.id) },
                        enabled = state.apiTarget.isReady,
                        modifier = Modifier.testTag(AssistantTestTags.retry(plan.item.parameters.opponentName)),
                    ) { Text(stringResource(R.string.action_retry)) }
                }
            },
        )
        AssistantStep.PREVIEW -> state.openPlan?.let { plan ->
            Column(modifier) {
                ActualCost(plan.item.response?.cost, state.apiTarget)
                PreviewStep(
                    snapshot = snapshot,
                    plan = plan,
                    isSaving = state.isSaving,
                    actions = PreviewActions(
                        onSave = viewModel::onSaveRequest,
                        onEdit = viewModel::onEditRequest,
                        onRegenerate = viewModel::onRegenerateRequest,
                        onDiscard = viewModel::onDiscardRequest,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** What the API request of the shown result cost. */
@Composable
private fun ActualCost(cost: RequestCost?, target: ApiTarget) {
    if (cost == null) return
    Text(
        requestCostText(cost, target.costDisplay),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .padding(horizontal = Spacing.m, vertical = Spacing.xs)
            .testTag(AssistantTestTags.COST),
    )
}

@Composable
private fun importProblemText(problem: ImportProblem): String = when (problem) {
    is ImportProblem.Unreadable -> parseErrorText(problem.error)
    is ImportProblem.Rejected -> problem.errors.map { planErrorText(it) }.joinToString("\n")
}

@Composable
private fun QuestionDialog(
    question: AssistantQuestion,
    emptyMatchups: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (title, message, confirm) = when (question) {
        AssistantQuestion.EXIT ->
            Triple(R.string.ai_question_exit_title, R.string.ai_question_exit, R.string.ai_question_exit_confirm)
        AssistantQuestion.REPLACE_RESULTS ->
            Triple(R.string.ai_question_replace_title, R.string.ai_question_replace, R.string.ai_continue)
        AssistantQuestion.REGENERATE ->
            Triple(R.string.ai_regenerate, R.string.ai_question_regenerate, R.string.ai_regenerate)
        AssistantQuestion.DISCARD ->
            Triple(R.string.ai_discard, R.string.ai_question_discard, R.string.ai_discard)
        AssistantQuestion.EXIT_WITH_EMPTY -> Triple(
            R.string.ai_question_exit_title,
            R.string.ai_question_exit_empty,
            R.string.ai_question_exit_confirm,
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Text(
                if (question == AssistantQuestion.EXIT_WITH_EMPTY) {
                    stringResource(message, emptyMatchups)
                } else {
                    stringResource(message)
                },
            )
        },
        confirmButton = {
            TertiaryButton(onClick = onConfirm, modifier = Modifier.testTag(AssistantTestTags.QUESTION_CONFIRM)) {
                Text(stringResource(confirm))
            }
        },
        dismissButton = { TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A matchup of the same name exists: create another, update a chosen one, or do nothing. */
@Composable
private fun DuplicateDialog(state: AssistantUiState, viewModel: SideboardAssistantViewModel) {
    val duplicate = state.duplicateName ?: return
    AlertDialog(
        onDismissRequest = viewModel::onDuplicateCancel,
        title = {
            Text(
                stringResource(
                    if (duplicate.isRevision) R.string.ai_revision_save_title else R.string.ai_duplicate_title,
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(
                        if (duplicate.isRevision) R.string.ai_revision_save_message else R.string.ai_duplicate_message,
                        duplicate.existing.first().matchup.opponentName,
                    ),
                )
                duplicate.existing.forEach { plan ->
                    TertiaryButton(
                        onClick = { viewModel.onDuplicateUpdate(plan.matchup.id) },
                        modifier = Modifier
                            .padding(top = Spacing.xs)
                            .testTag(AssistantTestTags.duplicateUpdate(plan.matchup.id)),
                    ) {
                        Text(
                            stringResource(
                                R.string.ai_duplicate_update,
                                plan.matchup.opponentName,
                                playOrderCounts(plan),
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TertiaryButton(
                onClick = viewModel::onDuplicateCreateAnother,
                modifier = Modifier.testTag(AssistantTestTags.DUPLICATE_CREATE),
            ) { Text(stringResource(R.string.ai_duplicate_create)) }
        },
        dismissButton = {
            TertiaryButton(onClick = viewModel::onDuplicateCancel) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
