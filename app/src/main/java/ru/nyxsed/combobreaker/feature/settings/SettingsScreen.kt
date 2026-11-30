package ru.nyxsed.combobreaker.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.ui.UiState

object SettingsTestTags {
    const val APPEARANCE = "settings_appearance"
    const val AI_SETTINGS = "settings_ai"
    const val BACKUP = "settings_backup"
}

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenBackup: () -> Unit,
    viewModel: AppearanceViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        theme = (state.settings as? UiState.Success)?.data?.theme,
        onNavigateBack = onNavigateBack,
        onOpenAppearance = onOpenAppearance,
        onOpenAiSettings = onOpenAiSettings,
        onOpenBackup = onOpenBackup,
    )
}

/** @param theme the applied theme, `null` until the settings are read. */
@Composable
fun SettingsContent(
    theme: AppTheme?,
    onNavigateBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenBackup: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.settings_title),
        onNavigateBack = onNavigateBack,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(stringResource(R.string.settings_section_appearance))
            Entry(
                title = stringResource(R.string.settings_theme_entry),
                description = theme?.let { stringResource(R.string.settings_current_theme, stringResource(it.nameRes())) },
                onClick = onOpenAppearance,
                tag = SettingsTestTags.APPEARANCE,
            )
            SectionHeader(stringResource(R.string.ai_title))
            Entry(
                title = stringResource(R.string.ai_settings_title),
                description = stringResource(R.string.ai_settings_entry_description),
                onClick = onOpenAiSettings,
                tag = SettingsTestTags.AI_SETTINGS,
            )
            SectionHeader(stringResource(R.string.settings_section_data))
            Entry(
                title = stringResource(R.string.backup_title),
                description = stringResource(R.string.settings_backup_description),
                onClick = onOpenBackup,
                tag = SettingsTestTags.BACKUP,
            )
            SectionHeader(stringResource(R.string.settings_section_about))
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_local_data)) },
                supportingContent = { Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) },
            )
        }
    }
}

/** A row that opens another screen. */
@Composable
private fun Entry(title: String, description: String?, onClick: () -> Unit, tag: String) {
    ListItem(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag),
        headlineContent = { Text(title) },
        supportingContent = description?.let { { Text(it) } },
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    ComboBreakerTheme {
        SettingsContent(AppTheme.MOXFIELD, onNavigateBack = {}, onOpenAppearance = {}, onOpenAiSettings = {}, onOpenBackup = {})
    }
}
