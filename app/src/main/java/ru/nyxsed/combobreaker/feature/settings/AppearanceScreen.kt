package ru.nyxsed.combobreaker.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.HighlightCard
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedRadioButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.appThemeTokens
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes

object AppearanceTestTags {
    const val LIST = "appearance_list"
    const val APPLY = "appearance_apply"
    fun theme(theme: AppTheme) = "appearance_theme_$theme"
    fun mode(mode: ThemeMode) = "appearance_mode_$mode"
}

/** Names of themes are the same in every language. */
internal fun AppTheme.nameRes(): Int = when (this) {
    AppTheme.MOXFIELD -> R.string.app_theme_moxfield
    AppTheme.STARDUST -> R.string.app_theme_stardust
    AppTheme.CYBERPUNK -> R.string.app_theme_cyberpunk
}

private fun AppTheme.descriptionRes(): Int = when (this) {
    AppTheme.MOXFIELD -> R.string.app_theme_moxfield_description
    AppTheme.STARDUST -> R.string.app_theme_stardust_description
    AppTheme.CYBERPUNK -> R.string.app_theme_cyberpunk_description
}

@Composable
internal fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun AppearanceScreen(onNavigateBack: () -> Unit, viewModel: AppearanceViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AppearanceContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onThemePreview = viewModel::onThemePreview,
        onApply = viewModel::onApply,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onActionErrorShown = viewModel::onActionErrorShown,
        onRetry = viewModel::onRetry,
    )
}

@Composable
fun AppearanceContent(
    state: AppearanceUiState,
    onNavigateBack: () -> Unit,
    onThemePreview: (AppTheme) -> Unit,
    onApply: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onActionErrorShown: () -> Unit,
    onRetry: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = state.actionError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onActionErrorShown()
        }
    }
    ScreenScaffold(
        title = stringResource(R.string.settings_section_appearance),
        onNavigateBack = onNavigateBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = { ApplyBar(state, onApply) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.settings, modifier = modifier, onRetry = onRetry) { settings ->
            Choices(state, settings, onThemePreview, onThemeModeSelected, modifier)
        }
    }
}

@Composable
private fun Choices(
    state: AppearanceUiState,
    settings: AppThemeSettings,
    onThemePreview: (AppTheme) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    modifier: Modifier,
) {
    val isDark = settings.themeMode.isDark()
    LazyColumn(
        modifier = modifier.testTag(AppearanceTestTags.LIST),
        contentPadding = PaddingValues(bottom = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        item(key = "mode") {
            Column {
                SectionHeader(stringResource(R.string.appearance_mode))
                ThemedSegmentedControl(
                    options = ThemeMode.entries,
                    selected = settings.themeMode,
                    label = { stringResource(if (it == ThemeMode.SYSTEM) R.string.theme_system_short else it.labelRes()) },
                    onSelected = onThemeModeSelected,
                    modifier = Modifier.padding(horizontal = Spacing.m),
                    testTag = { AppearanceTestTags.mode(it) },
                )
            }
        }
        item(key = "themes") {
            Column(
                Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                SectionHeader(stringResource(R.string.appearance_theme))
                AppTheme.entries.forEach { theme ->
                    ThemeOption(
                        theme = theme,
                        isDark = isDark,
                        isShown = theme == state.shownTheme,
                        isApplied = theme == settings.theme,
                        onClick = { onThemePreview(theme) },
                    )
                }
            }
        }
        item(key = "preview_title") {
            SectionHeader(stringResource(R.string.appearance_preview, stringResource(state.shownTheme.nameRes())))
        }
        item(key = "preview") {
            // The theme being looked at applies inside this frame only.
            ComboBreakerTheme(theme = state.shownTheme, darkTheme = isDark) {
                ThemePreview(
                    Modifier.border(2.dp, MaterialTheme.tokens.effects.selectedBorder),
                )
            }
        }
    }
}

@Composable
private fun ThemeOption(
    theme: AppTheme,
    isDark: Boolean,
    isShown: Boolean,
    isApplied: Boolean,
    onClick: () -> Unit,
) {
    val modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = Spacing.m)
        .semantics {
            selected = isShown
            role = Role.RadioButton
        }
        .testTag(AppearanceTestTags.theme(theme))
    val content: @Composable () -> Unit = {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ThemedRadioButton(selected = isShown, onClick = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(theme.nameRes()), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(theme.descriptionRes()), style = MaterialTheme.typography.bodySmall)
                if (isApplied) StatusBadge(stringResource(R.string.appearance_applied))
            }
            Swatches(theme, isDark)
        }
    }
    if (isShown) {
        HighlightCard(modifier = modifier, onClick = onClick) { content() }
    } else {
        ContentCard(modifier = modifier, onClick = onClick) { content() }
    }
}

private const val SWATCHES = 4

/** The main colors of a theme, from its own tokens. */
@Composable
private fun Swatches(theme: AppTheme, isDark: Boolean) {
    val tokens = remember(theme, isDark) { appThemeTokens(theme, isDark) }
    Surface(color = tokens.colors.background, shape = tokens.shapes.chip) {
        Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                tokens.colors.action,
                tokens.colors.primary,
                tokens.colors.accent,
                tokens.colors.tertiary,
                tokens.colors.secondary,
            )
                .distinct()
                .take(SWATCHES)
                .forEach { color ->
                    Box(
                        Modifier
                            .size(14.dp)
                            .background(color, tokens.shapes.badge),
                    )
                }
        }
    }
}

@Composable
private fun ApplyBar(state: AppearanceUiState, onApply: () -> Unit) {
    Surface(color = MaterialTheme.tokens.colors.surfaceElevated) {
        PrimaryButton(
            onClick = onApply,
            enabled = state.canApply,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.s)
                .testTag(AppearanceTestTags.APPLY),
        ) {
            Text(stringResource(if (state.canApply) R.string.appearance_apply else R.string.appearance_applied))
        }
    }
}
