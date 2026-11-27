package ru.nyxsed.combobreaker.feature.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.BuildConfig
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.model.AppSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes

object SettingsTestTags {
    const val AI_SETTINGS = "settings_ai"
}

@Composable
fun SettingsScreen(onOpenAiSettings: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        isDynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onDynamicColorChanged = viewModel::onDynamicColorChanged,
        onActionErrorShown = viewModel::onActionErrorShown,
        onOpenAiSettings = onOpenAiSettings,
    )
}

@Composable
fun SettingsContent(
    state: SettingsScreenState,
    isDynamicColorSupported: Boolean,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onActionErrorShown: () -> Unit,
    onOpenAiSettings: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val actionErrorMessage = state.actionError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(actionErrorMessage) {
        if (actionErrorMessage != null) {
            snackbarHostState.showSnackbar(actionErrorMessage)
            onActionErrorShown()
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.settings_title),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.settings, modifier = contentModifier) { settings ->
            Column(modifier = contentModifier.verticalScroll(rememberScrollState())) {
                AppearanceSection(settings, isDynamicColorSupported, onThemeModeSelected, onDynamicColorChanged)
                AssistantSection(onOpenAiSettings)
                AboutSection()
            }
        }
    }
}

@Composable
private fun AppearanceSection(
    settings: AppSettings,
    isDynamicColorSupported: Boolean,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
) {
    SectionHeader(stringResource(R.string.settings_section_appearance))
    Column(Modifier.selectableGroup()) {
        ThemeMode.entries.forEach { mode ->
            val selected = settings.themeMode == mode
            ListItem(
                modifier = Modifier.selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = { onThemeModeSelected(mode) },
                ),
                headlineContent = { Text(stringResource(mode.labelRes())) },
                leadingContent = { RadioButton(selected = selected, onClick = null) },
            )
        }
    }
    if (isDynamicColorSupported) {
        ListItem(
            modifier = Modifier.toggleable(
                value = settings.useDynamicColor,
                role = Role.Switch,
                onValueChange = onDynamicColorChanged,
            ),
            headlineContent = { Text(stringResource(R.string.settings_dynamic_color)) },
            supportingContent = { Text(stringResource(R.string.settings_dynamic_color_description)) },
            trailingContent = { Switch(checked = settings.useDynamicColor, onCheckedChange = null) },
        )
    }
}

@Composable
private fun AssistantSection(onOpenAiSettings: () -> Unit) {
    SectionHeader(stringResource(R.string.ai_title))
    ListItem(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onOpenAiSettings)
            .testTag(SettingsTestTags.AI_SETTINGS),
        headlineContent = { Text(stringResource(R.string.ai_settings_title)) },
        supportingContent = { Text(stringResource(R.string.ai_settings_entry_description)) },
    )
}

@Composable
private fun AboutSection() {
    SectionHeader(stringResource(R.string.settings_section_about))
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_local_data)) },
        supportingContent = { Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) },
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    ComboBreakerTheme {
        SettingsContent(
            state = SettingsScreenState(settings = UiState.Success(AppSettings())),
            isDynamicColorSupported = true,
            onThemeModeSelected = {},
            onDynamicColorChanged = {},
            onActionErrorShown = {},
            onOpenAiSettings = {},
        )
    }
}
