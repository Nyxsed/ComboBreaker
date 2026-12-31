package ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.NoticeBanner
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedCheckbox
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceCard
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceCardOrigin
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceError
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceIssue
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceWarning
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.RejectedReplacement
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdvice
import ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.viewmodel.SideboardAdviceStep
import ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.viewmodel.SideboardAdviceUiState
import ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.viewmodel.SideboardAdviceViewModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.BulletSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Choice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.FieldLabel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.SourceList
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.generationFailureText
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

object SideboardAdviceTestTags {
    const val FORM = "sideboard_advice_form"
    const val INSTRUCTIONS = "sideboard_advice_instructions"
    const val USE_NOTES = "sideboard_advice_use_notes"
    const val USE_META = "sideboard_advice_use_meta"
    const val SUBMIT = "sideboard_advice_submit"
    const val PREVIEW = "sideboard_advice_preview"
    const val SUMMARY = "sideboard_advice_summary"
    const val ERRORS = "sideboard_advice_errors"
    const val REJECTED = "sideboard_advice_rejected"
    const val VERIFYING = "sideboard_advice_verifying"
    const val VERIFY_RETRY = "sideboard_advice_verify_retry"
    const val NO_REPLACEMENTS = "sideboard_advice_no_replacements"
    const val ASK_AGAIN = "sideboard_advice_ask_again"
    const val DONE = "sideboard_advice_done"
    fun replacement(index: Int) = "sideboard_advice_replacement_$index"
}

/** A review of the current sideboard with concrete swaps for unused or rarely used cards. */
@Composable
fun SideboardAdviceScreen(
    onClose: () -> Unit,
    onOpenAiSettings: () -> Unit,
    viewModel: SideboardAdviceViewModel = hiltViewModel(),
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
        title = stringResource(R.string.sideboard_advice_title),
        onNavigateBack = viewModel::onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (state.session.step == SideboardAdviceStep.PREVIEW) AdvicePreviewBar(viewModel)
        },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.deck, modifier = modifier, onRetry = viewModel::onRetry) { snapshot ->
            when (state.session.step) {
                SideboardAdviceStep.FORM -> AdviceForm(snapshot, state, viewModel, onOpenAiSettings, modifier)
                SideboardAdviceStep.EXCHANGE -> AdviceExchange(state, viewModel, onOpenAiSettings, modifier)
                SideboardAdviceStep.PREVIEW -> {
                    LaunchedEffect(Unit) { viewModel.onPreviewShown() }
                    AdvicePreview(state, viewModel, modifier)
                }
            }
        }
    }

    if (state.isConfirmingSend) {
        val sendsNotes = state.session.parameters.includeUserNotes && !state.userNotes.isNullOrBlank()
        SendDialog(
            request = SendRequest(
                listOf(0),
                state.session.parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH,
                state.costEstimate,
            ),
            target = state.apiTarget,
            onConfirm = viewModel::onSendConfirm,
            onDismiss = viewModel::onSendDismiss,
            dataText = listOfNotNull(
                stringResource(if (sendsNotes) R.string.sideboard_advice_send_data_notes else R.string.sideboard_advice_send_data),
                stringResource(R.string.ai_send_data_meta).takeIf { state.sendsLocalMeta },
            ).joinToString(" "),
        )
    }
}

@Composable
private fun AdviceForm(
    snapshot: DeckSnapshot,
    state: SideboardAdviceUiState,
    viewModel: SideboardAdviceViewModel,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier,
) {
    val parameters = state.session.parameters
    val isApi = state.session.interaction == AIInteractionMode.API
    val isWeb = parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH
    val sideboardCards = snapshot.cardsOf(SnapshotSection.SIDEBOARD).sumOf { it.quantity }
    Column(
        modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.m)
            .testTag(SideboardAdviceTestTags.FORM),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(
            snapshot.deckName,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(
                R.string.coach_deck_summary,
                stringResource(snapshot.format.labelRes()),
                snapshot.cardsOf(SnapshotSection.MAINBOARD).sumOf { it.quantity },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(stringResource(R.string.sideboard_advice_form_hint), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(
                R.string.sideboard_advice_sideboard_stats,
                sideboardCards,
                state.sideboardSummary.unused.size,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (sideboardCards == 0) {
            NoticeBanner(stringResource(R.string.matchup_editor_no_sideboard))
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
            tag = SideboardAdviceTestTags.INSTRUCTIONS,
        )
        if (!state.userNotes.isNullOrBlank()) {
            CheckRow(
                checked = parameters.includeUserNotes,
                onChange = { value -> viewModel.onParametersChange { it.copy(includeUserNotes = value) } },
                text = stringResource(R.string.coach_use_notes),
                tag = SideboardAdviceTestTags.USE_NOTES,
            )
        }
        if (!state.localMeta.isNullOrBlank()) {
            CheckRow(
                checked = parameters.includeLocalMeta,
                onChange = { value -> viewModel.onParametersChange { it.copy(includeLocalMeta = value) } },
                text = stringResource(R.string.sideboard_advice_use_meta),
                tag = SideboardAdviceTestTags.USE_META,
            )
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
            enabled = sideboardCards > 0 &&
                (!isApi || (state.apiTarget.isReady && (!isWeb || state.apiTarget.canSearchWeb))),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(SideboardAdviceTestTags.SUBMIT),
        ) { Text(stringResource(R.string.sideboard_advice_submit)) }
    }
}

@Composable
private fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, text: String, tag: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThemedCheckbox(checked = checked, onCheckedChange = null)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AdviceExchange(
    state: SideboardAdviceUiState,
    viewModel: SideboardAdviceViewModel,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier,
) {
    val session = state.session
    if (session.interaction == AIInteractionMode.API) {
        ApiExchangeStep(
            title = stringResource(R.string.sideboard_advice_request_title),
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
                Column(Modifier.padding(horizontal = Spacing.m)) {
                    InteractionChoice(
                        interaction = session.interaction,
                        target = state.apiTarget,
                        onChange = viewModel::onInteractionChange,
                        onOpenSettings = onOpenAiSettings,
                    )
                }
                ExchangeStep(
                    title = stringResource(R.string.sideboard_advice_request_title),
                    key = "sideboard_advice",
                    prompt = prompt,
                    problemText = state.importError?.let { parseErrorText(it) },
                    onImport = viewModel::onImport,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AdvicePreview(
    state: SideboardAdviceUiState,
    viewModel: SideboardAdviceViewModel,
    modifier: Modifier,
) {
    val validation = state.validation ?: return
    LazyColumn(
        modifier.testTag(SideboardAdviceTestTags.PREVIEW),
        contentPadding = PaddingValues(bottom = Spacing.l),
    ) {
        item(key = "checks") {
            Column(
                Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(stringResource(R.string.sideboard_advice_preview_hint), style = MaterialTheme.typography.bodyMedium)
                state.session.response?.answer?.cost?.let {
                    Text(
                        requestCostText(it, state.apiTarget.costDisplay),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag(AssistantTestTags.COST),
                    )
                }
                if (validation.errors.isNotEmpty()) {
                    NoticeBanner(
                        validation.errors.map { adviceErrorText(it) }.joinToString("\n"),
                        Modifier.testTag(SideboardAdviceTestTags.ERRORS),
                        isError = true,
                    )
                }
                validation.warnings.forEach { warning ->
                    when (warning) {
                        is AdviceWarning.UnverifiedCards ->
                            NoticeBanner(stringResource(R.string.sideboard_advice_warning_unverified, warning.count))
                    }
                }
                if (state.isVerifying) {
                    Column(Modifier.testTag(SideboardAdviceTestTags.VERIFYING)) {
                        Text(stringResource(R.string.sideboard_advice_verifying), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                } else if (validation.warnings.any { it is AdviceWarning.UnverifiedCards }) {
                    SecondaryButton(
                        onClick = viewModel::onVerifyRetry,
                        modifier = Modifier.testTag(SideboardAdviceTestTags.VERIFY_RETRY),
                    ) { Text(stringResource(R.string.sideboard_advice_verify_retry)) }
                }
            }
        }
        if (validation.rejected.isNotEmpty()) {
            item(key = "rejected") {
                Column(Modifier.testTag(SideboardAdviceTestTags.REJECTED)) {
                    SectionHeader(stringResource(R.string.sideboard_advice_rejected, validation.rejected.size))
                    validation.rejected.forEach {
                        Text(
                            "• " + rejectedText(it),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = Spacing.m),
                        )
                    }
                }
            }
        }
        validation.advice?.takeIf { validation.errors.isEmpty() }?.let { advice ->
            item(key = "summary") {
                AdviceSummary(advice)
            }
            if (advice.replacements.isEmpty()) {
                item(key = "no_replacements") {
                    Text(
                        stringResource(R.string.sideboard_advice_no_replacements),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(horizontal = Spacing.m, vertical = Spacing.s)
                            .testTag(SideboardAdviceTestTags.NO_REPLACEMENTS),
                    )
                }
            } else {
                itemsIndexed(advice.replacements, key = { index, _ -> "replacement_$index" }) { index, replacement ->
                    ContentCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.m, vertical = Spacing.xs)
                            .testTag(SideboardAdviceTestTags.replacement(index)),
                    ) {
                        Column(
                            Modifier.padding(Spacing.m),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        ) {
                            Text(
                                stringResource(
                                    R.string.sideboard_advice_swap_remove,
                                    replacement.quantity,
                                    replacement.remove.name,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                stringResource(
                                    R.string.sideboard_advice_swap_add,
                                    replacement.quantity,
                                    replacement.add.name,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            replacement.add.statusText()?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                            ManaText(replacement.reason, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (advice.assumptions.isNotEmpty()) {
                item(key = "assumptions") {
                    BulletSection(stringResource(R.string.ai_assumptions), advice.assumptions)
                }
            }
            if (advice.warnings.isNotEmpty()) {
                item(key = "warnings") {
                    BulletSection(stringResource(R.string.ai_model_warnings), advice.warnings)
                }
            }
            if (advice.sources.isNotEmpty()) {
                item(key = "sources") {
                    SectionHeader(stringResource(R.string.ai_sources))
                    SourceList(
                        advice.sources,
                        advice.sourceOrigin,
                        Modifier.padding(horizontal = Spacing.m),
                    )
                }
            }
        }
    }
}

@Composable
private fun AdviceSummary(advice: SideboardAdvice) {
    Column(
        Modifier
            .padding(horizontal = Spacing.m, vertical = Spacing.s)
            .testTag(SideboardAdviceTestTags.SUMMARY),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        SectionHeader(stringResource(R.string.sideboard_advice_summary_title))
        ManaText(advice.summary, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun AdvicePreviewBar(viewModel: SideboardAdviceViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        SecondaryButton(
            onClick = viewModel::onAskAgain,
            modifier = Modifier.testTag(SideboardAdviceTestTags.ASK_AGAIN),
        ) { Text(stringResource(R.string.sideboard_advice_ask_again)) }
        PrimaryButton(
            onClick = viewModel::onBack,
            modifier = Modifier
                .weight(1f)
                .testTag(SideboardAdviceTestTags.DONE),
        ) { Text(stringResource(R.string.coach_done)) }
    }
}

@Composable
private fun AdviceCard.statusText(): String? = when (origin) {
    AdviceCardOrigin.IN_DECK -> null
    AdviceCardOrigin.EXTERNAL_VERIFIED -> stringResource(R.string.sideboard_advice_external_verified)
    AdviceCardOrigin.EXTERNAL_UNVERIFIED -> stringResource(R.string.sideboard_advice_external_unverified)
}

@Composable
private fun adviceErrorText(error: AdviceError): String = when (error) {
    is AdviceError.UnsupportedSchemaVersion ->
        stringResource(R.string.sideboard_advice_error_version, error.version)
    is AdviceError.FingerprintMismatch ->
        stringResource(R.string.sideboard_advice_error_fingerprint, error.expected, error.found)
    is AdviceError.FormatMismatch ->
        stringResource(R.string.sideboard_advice_error_format, error.expected, error.found)
    AdviceError.EmptySummary -> stringResource(R.string.sideboard_advice_error_summary)
}

@Composable
private fun adviceIssueText(issue: AdviceIssue): String = when (issue) {
    is AdviceIssue.UnknownCard -> stringResource(R.string.sideboard_advice_issue_unknown_card, issue.ref)
    is AdviceIssue.NotInSideboard -> stringResource(R.string.sideboard_advice_issue_not_in_sideboard, issue.name)
    is AdviceIssue.WrongSection -> stringResource(R.string.sideboard_advice_issue_wrong_section, issue.name)
    is AdviceIssue.TooManyRemoved ->
        stringResource(R.string.sideboard_advice_issue_too_many_removed, issue.name, issue.requested, issue.available)
    is AdviceIssue.SameCard -> stringResource(R.string.sideboard_advice_issue_same_card, issue.name)
    is AdviceIssue.OverCopyLimit -> stringResource(R.string.sideboard_advice_issue_copy_limit, issue.name, issue.limit)
    is AdviceIssue.CardNotFound -> stringResource(R.string.sideboard_advice_issue_card_not_found, issue.name)
    is AdviceIssue.NotLegal -> stringResource(R.string.sideboard_advice_issue_not_legal, issue.name)
    is AdviceIssue.OutsideColorIdentity ->
        stringResource(R.string.sideboard_advice_issue_color_identity, issue.name)
    AdviceIssue.UnclearCard -> stringResource(R.string.sideboard_advice_issue_unclear_card)
    AdviceIssue.EmptyReason -> stringResource(R.string.sideboard_advice_issue_empty_reason)
    AdviceIssue.MissingQuantity -> stringResource(R.string.sideboard_advice_issue_missing_quantity)
}

@Composable
private fun rejectedText(item: RejectedReplacement): String {
    val add = item.addCardLabel.ifBlank { "?" }
    return stringResource(R.string.sideboard_advice_rejected_line, item.removeCardRef, add, adviceIssueText(item.issue))
}
