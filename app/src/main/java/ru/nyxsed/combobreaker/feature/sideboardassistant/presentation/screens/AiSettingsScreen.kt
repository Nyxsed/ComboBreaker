package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedRadioButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSwitch
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostCurrency
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostDisplay
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.OutputPreference
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Choice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Notice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.displayName
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.llmErrorText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.modelCapabilities
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.modelPrice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AiSettingsData
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AiSettingsMessage
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AiSettingsUiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AiSettingsViewModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.ConnectionCheck

object AiSettingsTestTags {
    const val LIST = "ai_settings"
    const val ALLOW = "ai_settings_allow"
    const val KEY_FIELD = "ai_settings_key"
    const val KEY_SAVE = "ai_settings_key_save"
    const val KEY_DELETE = "ai_settings_key_delete"
    const val KEY_STATUS = "ai_settings_key_status"
    const val CHECK = "ai_settings_check"
    const val CHECK_RESULT = "ai_settings_check_result"
    const val REFRESH = "ai_settings_refresh"
    const val CURRENT_MODEL = "ai_settings_current_model"
    const val MODEL_FILTER = "ai_settings_model_filter"
    const val MODEL_ID = "ai_settings_model_id"
    const val MODEL_ID_USE = "ai_settings_model_id_use"
    const val WEB_SEARCH = "ai_settings_web_search"
    fun provider(provider: AIProviderType?) = "ai_settings_provider_${provider ?: "MANUAL"}"
    fun model(id: String) = "ai_settings_model_$id"
}

@Composable
fun AiSettingsScreen(onNavigateBack: () -> Unit, viewModel: AiSettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val message = state.message?.let {
        stringResource(
            when (it) {
                AiSettingsMessage.KEY_NOT_SAVED -> R.string.ai_settings_key_not_saved
                AiSettingsMessage.NOT_SAVED -> R.string.ai_settings_not_saved
            },
        )
    }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.ai_settings_title),
        onNavigateBack = onNavigateBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.data, modifier = modifier, onRetry = viewModel::onRetry) { data ->
            SettingsList(state, data, viewModel, modifier)
        }
    }
}

@Composable
private fun SettingsList(
    state: AiSettingsUiState,
    data: AiSettingsData,
    viewModel: AiSettingsViewModel,
    modifier: Modifier,
) {
    val settings = data.settings
    var filter by rememberSaveable(settings.provider) { mutableStateOf("") }
    val padded = Modifier.padding(horizontal = Spacing.m)
    LazyColumn(
        modifier = modifier
            .imePadding()
            .testTag(AiSettingsTestTags.LIST),
        contentPadding = PaddingValues(bottom = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        item(key = "allow") {
            SwitchRow(
                title = stringResource(R.string.ai_settings_allow),
                description = stringResource(R.string.ai_settings_allow_description),
                checked = settings.isApiAllowed,
                onChange = viewModel::onApiAllowedChange,
                tag = AiSettingsTestTags.ALLOW,
            )
        }
        item(key = "cost") { Notice(stringResource(R.string.ai_cost_warning), padded) }
        item(key = "providers") {
            Column {
                SectionHeader(stringResource(R.string.ai_settings_provider))
                (listOf<AIProviderType?>(null) + state.providers).forEach { provider ->
                    ListItem(
                        headlineContent = {
                            Text(provider?.displayName() ?: stringResource(R.string.ai_settings_manual_only))
                        },
                        leadingContent = { ThemedRadioButton(selected = settings.provider == provider, onClick = null) },
                        modifier = Modifier
                            .selectable(
                                selected = settings.provider == provider,
                                role = Role.RadioButton,
                                onClick = { viewModel.onProviderChange(provider) },
                            )
                            .testTag(AiSettingsTestTags.provider(provider)),
                    )
                }
            }
        }
        val provider = settings.provider ?: return@LazyColumn
        item(key = "key_$provider") { KeySection(state, data, provider, viewModel) }
        item(key = "current_model") {
            CurrentModel(provider, settings.model, settings.costDisplay(), state, data.hasKey, viewModel)
        }
        models(state, settings, filter, { filter = it }, viewModel)
        item(key = "manual_model_$provider") { ManualModel(viewModel::onModelIdEntered) }
        item(key = "options") { Options(settings, viewModel) }
    }
}

@Composable
private fun KeySection(
    state: AiSettingsUiState,
    data: AiSettingsData,
    provider: AIProviderType,
    viewModel: AiSettingsViewModel,
) {
    // Deliberately not saveable: the key must not end up in the saved instance state.
    var key by remember(provider) { mutableStateOf("") }
    var isDeleting by remember { mutableStateOf(false) }
    SectionHeader(stringResource(R.string.ai_settings_key))
    Column(Modifier.padding(horizontal = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            stringResource(if (data.hasKey) R.string.ai_settings_key_stored else R.string.ai_settings_key_missing),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag(AiSettingsTestTags.KEY_STATUS),
        )
        ThemedTextField(
            value = key,
            onValueChange = { key = it },
            label = {
                Text(
                    stringResource(
                        if (data.hasKey) R.string.ai_settings_key_new else R.string.ai_settings_key_enter,
                        provider.displayName(),
                    ),
                )
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AiSettingsTestTags.KEY_FIELD),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            PrimaryButton(
                onClick = {
                    viewModel.onKeySave(key)
                    key = ""
                },
                enabled = key.isNotBlank(),
                modifier = Modifier.testTag(AiSettingsTestTags.KEY_SAVE),
            ) { Text(stringResource(if (data.hasKey) R.string.ai_settings_key_replace else R.string.action_save)) }
            if (data.hasKey) {
                SecondaryButton(
                    onClick = { isDeleting = true },
                    modifier = Modifier.testTag(AiSettingsTestTags.KEY_DELETE),
                ) { Text(stringResource(R.string.action_delete)) }
            }
        }
        Text(stringResource(R.string.ai_settings_key_security), style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SecondaryButton(
                onClick = viewModel::onCheckConnection,
                enabled = data.hasKey && state.connection != ConnectionCheck.Checking,
                modifier = Modifier.testTag(AiSettingsTestTags.CHECK),
            ) { Text(stringResource(R.string.ai_settings_check)) }
            if (state.connection == ConnectionCheck.Checking) CircularProgressIndicator()
        }
        when (val connection = state.connection) {
            ConnectionCheck.Accepted -> Text(
                stringResource(R.string.ai_settings_check_ok),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag(AiSettingsTestTags.CHECK_RESULT),
            )
            is ConnectionCheck.Failed -> Notice(
                llmErrorText(connection.error),
                Modifier.testTag(AiSettingsTestTags.CHECK_RESULT),
                isError = true,
            )
            ConnectionCheck.NotChecked, ConnectionCheck.Checking -> Unit
        }
    }

    if (isDeleting) {
        AlertDialog(
            onDismissRequest = { isDeleting = false },
            title = { Text(stringResource(R.string.ai_settings_key_delete_title)) },
            text = { Text(stringResource(R.string.ai_settings_key_delete_message, provider.displayName())) },
            confirmButton = {
                DestructiveButton(
                    onClick = {
                        isDeleting = false
                        viewModel.onKeyDelete()
                    },
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TertiaryButton(onClick = { isDeleting = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun CurrentModel(
    provider: AIProviderType,
    model: LLMModel?,
    display: CostDisplay,
    state: AiSettingsUiState,
    hasKey: Boolean,
    viewModel: AiSettingsViewModel,
) {
    SectionHeader(stringResource(R.string.ai_settings_model))
    Column(Modifier.padding(horizontal = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            model?.let { stringResource(R.string.ai_settings_current_model, it.id) }
                ?: stringResource(R.string.ai_settings_no_model),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag(AiSettingsTestTags.CURRENT_MODEL),
        )
        if (model != null) {
            Text(modelCapabilities(model), style = MaterialTheme.typography.bodySmall)
            modelPrice(provider, model, display)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SecondaryButton(
                onClick = viewModel::onRefreshModels,
                enabled = hasKey && !state.modelList.isLoading,
                modifier = Modifier.testTag(AiSettingsTestTags.REFRESH),
            ) { Text(stringResource(R.string.ai_settings_refresh_models)) }
            if (state.modelList.isLoading) CircularProgressIndicator()
        }
        state.modelList.error?.let { Notice(llmErrorText(it), isError = true) }
    }
}

private fun LazyListScope.models(
    state: AiSettingsUiState,
    settings: AIProviderSettings,
    filter: String,
    onFilterChange: (String) -> Unit,
    viewModel: AiSettingsViewModel,
) {
    val all = state.modelList.models
    if (all.isEmpty() || state.modelList.provider != settings.provider) return
    val words = filter.trim().split(' ').filter { it.isNotEmpty() }
    val matching = all.filter { model ->
        words.all { model.id.contains(it, ignoreCase = true) || model.name.contains(it, ignoreCase = true) }
    }
    item(key = "filter") {
        ThemedTextField(
            value = filter,
            onValueChange = onFilterChange,
            label = { Text(stringResource(R.string.ai_settings_model_filter, matching.size, all.size)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m)
                .testTag(AiSettingsTestTags.MODEL_FILTER),
        )
    }
    // A short list keeps the rest of the settings reachable; the filter finds the others.
    items(matching.take(MAX_MODELS), key = { "model_${it.id}" }) { model ->
        val selected = settings.model?.id == model.id
        ListItem(
            headlineContent = { Text(model.id) },
            supportingContent = {
                Column {
                    Text(modelCapabilities(model))
                    settings.provider?.let { provider ->
                        modelPrice(provider, model, settings.costDisplay())?.let { Text(it) }
                    }
                }
            },
            leadingContent = { ThemedRadioButton(selected = selected, onClick = null) },
            modifier = Modifier
                .selectable(selected = selected, role = Role.RadioButton, onClick = { viewModel.onModelChosen(model) })
                .testTag(AiSettingsTestTags.model(model.id)),
        )
    }
    if (matching.size > MAX_MODELS) {
        item(key = "more_models") {
            Text(
                stringResource(R.string.ai_settings_more_models, matching.size - MAX_MODELS),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = Spacing.m),
            )
        }
    }
}

@Composable
private fun ManualModel(onModelIdEntered: (String) -> Unit) {
    var id by rememberSaveable { mutableStateOf("") }
    Row(
        Modifier.padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        ThemedTextField(
            value = id,
            onValueChange = { id = it },
            label = { Text(stringResource(R.string.ai_settings_model_id)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            modifier = Modifier
                .weight(1f)
                .testTag(AiSettingsTestTags.MODEL_ID),
        )
        TertiaryButton(
            onClick = {
                onModelIdEntered(id)
                id = ""
            },
            enabled = id.isNotBlank(),
            modifier = Modifier.testTag(AiSettingsTestTags.MODEL_ID_USE),
        ) { Text(stringResource(R.string.ai_settings_use)) }
    }
}

@Composable
private fun Options(settings: AIProviderSettings, viewModel: AiSettingsViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionHeader(stringResource(R.string.ai_settings_request))
        SwitchRow(
            title = stringResource(R.string.ai_settings_web_search),
            description = stringResource(R.string.ai_settings_web_search_description),
            checked = settings.isWebSearchAllowed,
            onChange = viewModel::onWebSearchChange,
            tag = AiSettingsTestTags.WEB_SEARCH,
        )
        Column(Modifier.padding(horizontal = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.ai_settings_output), style = MaterialTheme.typography.labelLarge)
            Choice(
                options = OutputPreference.entries,
                selected = settings.outputPreference,
                label = {
                    stringResource(
                        when (it) {
                            OutputPreference.AUTO -> R.string.ai_output_auto
                            OutputPreference.JSON_ONLY -> R.string.ai_output_json
                            OutputPreference.PROMPT_ONLY -> R.string.ai_output_prompt
                        },
                    )
                },
                onSelected = viewModel::onOutputPreferenceChange,
                testTag = { "ai_settings_output_$it" },
            )
            Text(stringResource(R.string.ai_settings_output_description), style = MaterialTheme.typography.bodySmall)
            NumberField(
                initial = settings.maxOutputTokens.toString(),
                label = stringResource(R.string.ai_settings_max_tokens),
                hint = stringResource(
                    R.string.ai_settings_max_tokens_hint,
                    AIProviderSettings.MIN_OUTPUT_TOKENS,
                    AIProviderSettings.MAX_OUTPUT_TOKENS,
                ),
                keyboardType = KeyboardType.Number,
                onValue = { text -> text.toIntOrNull()?.let(viewModel::onMaxOutputTokensChange) },
            )
            NumberField(
                initial = settings.temperature?.toString().orEmpty(),
                label = stringResource(R.string.ai_settings_temperature),
                hint = stringResource(R.string.ai_settings_temperature_hint),
                keyboardType = KeyboardType.Decimal,
                onValue = { text ->
                    viewModel.onTemperatureChange(text.replace(',', '.').toDoubleOrNull())
                },
            )
        }
        SectionHeader(stringResource(R.string.ai_settings_cost))
        Column(Modifier.padding(horizontal = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Choice(
                options = CostCurrency.entries,
                selected = settings.costCurrency,
                label = {
                    stringResource(
                        when (it) {
                            CostCurrency.USD -> R.string.ai_currency_usd
                            CostCurrency.RUB -> R.string.ai_currency_rub
                        },
                    )
                },
                onSelected = viewModel::onCostCurrencyChange,
                testTag = { "ai_settings_currency_$it" },
            )
            if (settings.costCurrency == CostCurrency.RUB) {
                NumberField(
                    initial = settings.rubPerUsd?.toString().orEmpty(),
                    label = stringResource(R.string.ai_settings_rate),
                    hint = stringResource(R.string.ai_settings_rate_hint),
                    keyboardType = KeyboardType.Decimal,
                    onValue = { text ->
                        viewModel.onRubPerUsdChange(text.replace(',', '.').toDoubleOrNull())
                    },
                )
            }
        }
    }
}

private fun AIProviderSettings.costDisplay() = CostDisplay(costCurrency, rubPerUsd)

/** Keeps what was typed; the value is stored as soon as it can be read, within its limits. */
@Composable
private fun NumberField(
    initial: String,
    label: String,
    hint: String,
    keyboardType: KeyboardType,
    onValue: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    ThemedTextField(
        value = text,
        onValueChange = {
            text = it
            onValue(it)
        },
        label = { Text(label) },
        supportingText = { Text(hint) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = { ThemedSwitch(checked = checked, onCheckedChange = null) },
        modifier = Modifier
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .testTag(tag),
    )
}

private const val MAX_MODELS = 30
