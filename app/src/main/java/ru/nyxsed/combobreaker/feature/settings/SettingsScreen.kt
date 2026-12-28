package ru.nyxsed.combobreaker.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.BuildConfig
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSwitch
import ru.nyxsed.combobreaker.core.designsystem.theme.CoffeePalette
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.message
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.model.AppStorageInfo
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.formatBytes
import ru.nyxsed.combobreaker.core.ui.rememberNotificationPermissionRequest

object SettingsTestTags {
    const val APPEARANCE = "settings_appearance"
    const val AI_SETTINGS = "settings_ai"
    const val METAGAME = "settings_metagame"
    const val BACKUP = "settings_backup"
    const val UPDATE_CARDS = "settings_update_cards"
    const val CARD_IMAGES = "settings_card_images"
    const val CLEAR_IMAGES = "settings_clear_images"
    const val DATABASE = "settings_database"
    const val BACKGROUND_REFRESH = "settings_background_refresh"
    const val PRICE_NOTIFICATIONS = "settings_price_notifications"
    const val COFFEE = "settings_coffee"
}

private const val TIPS_URL = "https://pay.cloudtips.ru/p/a19650e0"

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenMetagame: () -> Unit,
    onOpenBackup: () -> Unit,
    viewModel: AppearanceViewModel = hiltViewModel(),
    cardUpdateViewModel: CardUpdateViewModel = hiltViewModel(),
    storageViewModel: StorageViewModel = hiltViewModel(),
    backgroundRefreshViewModel: BackgroundRefreshViewModel = hiltViewModel(),
    priceNotificationsViewModel: PriceNotificationsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cardUpdate by cardUpdateViewModel.uiState.collectAsStateWithLifecycle()
    val storage by storageViewModel.uiState.collectAsStateWithLifecycle()
    val backgroundRefresh by backgroundRefreshViewModel.enabled.collectAsStateWithLifecycle()
    val priceNotifications by priceNotificationsViewModel.enabled.collectAsStateWithLifecycle()
    val askNotificationPermission = rememberNotificationPermissionRequest()
    SettingsContent(
        theme = (state.settings as? UiState.Success)?.data?.theme,
        onNavigateBack = onNavigateBack,
        onOpenAppearance = onOpenAppearance,
        onOpenAiSettings = onOpenAiSettings,
        onOpenMetagame = onOpenMetagame,
        onOpenBackup = onOpenBackup,
        cardUpdate = cardUpdate,
        onUpdateCards = cardUpdateViewModel::onUpdate,
        onCancelCardUpdate = cardUpdateViewModel::onCancel,
        storage = storage,
        onClearImages = storageViewModel::onClearImages,
        onStorageErrorShown = storageViewModel::onErrorShown,
        backgroundRefresh = backgroundRefresh,
        onBackgroundRefreshChange = backgroundRefreshViewModel::onToggle,
        priceNotifications = priceNotifications,
        onPriceNotificationsChange = { enabled ->
            if (enabled) askNotificationPermission()
            priceNotificationsViewModel.onToggle(enabled)
        },
    )
}

/** @param theme the applied theme, `null` until the settings are read. */
@Composable
fun SettingsContent(
    theme: AppTheme?,
    onNavigateBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenMetagame: () -> Unit,
    onOpenBackup: () -> Unit,
    cardUpdate: CardUpdateUiState = CardUpdateUiState(),
    onUpdateCards: () -> Unit = {},
    onCancelCardUpdate: () -> Unit = {},
    storage: StorageUiState = StorageUiState(),
    onClearImages: () -> Unit = {},
    onStorageErrorShown: () -> Unit = {},
    backgroundRefresh: Boolean = true,
    onBackgroundRefreshChange: (Boolean) -> Unit = {},
    priceNotifications: Boolean = true,
    onPriceNotificationsChange: (Boolean) -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val storageError = storage.error
    val storageErrorMessage = if (storageError != null) storageError.message() else null
    LaunchedEffect(storageErrorMessage) {
        if (storageErrorMessage != null) {
            snackbarHostState.showSnackbar(storageErrorMessage)
            onStorageErrorShown()
        }
    }
    var showClearImagesDialog by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = stringResource(R.string.settings_title),
        onNavigateBack = onNavigateBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
            Entry(
                title = stringResource(R.string.metagame_title),
                description = stringResource(R.string.settings_metagame_description),
                onClick = onOpenMetagame,
                tag = SettingsTestTags.METAGAME,
            )
            SectionHeader(stringResource(R.string.settings_section_data))
            Entry(
                title = stringResource(R.string.backup_title),
                description = stringResource(R.string.settings_backup_description),
                onClick = onOpenBackup,
                tag = SettingsTestTags.BACKUP,
            )
            BackgroundRefreshEntry(backgroundRefresh, onBackgroundRefreshChange)
            PriceNotificationsEntry(priceNotifications, onPriceNotificationsChange)
            CardUpdateEntry(cardUpdate, onUpdateCards, onCancelCardUpdate)
            StorageEntries(storage, onClearImages = { showClearImagesDialog = true })
            SectionHeader(stringResource(R.string.settings_section_about))
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_local_data)) },
                supportingContent = { Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) },
            )
            CoffeeButton()
        }
    }

    if (showClearImagesDialog) {
        AlertDialog(
            onDismissRequest = { showClearImagesDialog = false },
            title = { Text(stringResource(R.string.settings_storage_clear_images_title)) },
            text = { Text(stringResource(R.string.settings_storage_clear_images_message)) },
            confirmButton = {
                DestructiveButton(
                    onClick = {
                        showClearImagesDialog = false
                        onClearImages()
                    },
                ) { Text(stringResource(R.string.action_clear)) }
            },
            dismissButton = {
                TertiaryButton(onClick = { showClearImagesDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** The switch of the daily background refresh of prices and card data. */
@Composable
private fun BackgroundRefreshEntry(enabled: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_background_refresh_title)) },
        supportingContent = { Text(stringResource(R.string.settings_background_refresh_description)) },
        trailingContent = { ThemedSwitch(checked = enabled, onCheckedChange = null) },
        modifier = Modifier
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(SettingsTestTags.BACKGROUND_REFRESH),
    )
}

/** The switch of notifications about new lowest prices of wish list cards. */
@Composable
private fun PriceNotificationsEntry(enabled: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_price_notifications_title)) },
        supportingContent = { Text(stringResource(R.string.settings_price_notifications_description)) },
        trailingContent = { ThemedSwitch(checked = enabled, onCheckedChange = null) },
        modifier = Modifier
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(SettingsTestTags.PRICE_NOTIFICATIONS),
    )
}

/** Sizes of the card images cache and the database; only the images can be cleared. */
@Composable
private fun StorageEntries(state: StorageUiState, onClearImages: () -> Unit) {
    val info = state.info
    val size = info?.let { formatBytes(it.cardImagesBytes) }
        ?: stringResource(R.string.settings_storage_calculating)
    ListItem(
        modifier = Modifier.testTag(SettingsTestTags.CARD_IMAGES),
        headlineContent = { Text(stringResource(R.string.settings_storage_card_images, size)) },
        trailingContent = {
            TertiaryButton(
                onClick = onClearImages,
                enabled = !state.isClearing && info != null && info.cardImagesBytes > 0L,
                modifier = Modifier.testTag(SettingsTestTags.CLEAR_IMAGES),
            ) { Text(stringResource(R.string.action_clear)) }
        },
    )
    val databaseSize = info?.let { formatBytes(it.databaseBytes) }
        ?: stringResource(R.string.settings_storage_calculating)
    ListItem(
        modifier = Modifier.testTag(SettingsTestTags.DATABASE),
        headlineContent = { Text(stringResource(R.string.settings_storage_database, databaseSize)) },
    )
}

/** Asks Scryfall about all cards of the decks: their data, legality and rulings. */
@Composable
private fun CardUpdateEntry(state: CardUpdateUiState, onUpdate: () -> Unit, onCancel: () -> Unit) {
    val outcome = state.outcome
    ListItem(
        modifier = Modifier
            .clickable(enabled = !state.isRunning, role = Role.Button, onClick = onUpdate)
            .testTag(SettingsTestTags.UPDATE_CARDS),
        headlineContent = { Text(stringResource(R.string.settings_update_cards)) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                val progress = state.progress?.takeIf { it.total > 0 }
                Text(
                    when {
                        progress != null -> stringResource(R.string.busy_refreshing, progress.done, progress.total)
                        state.isRunning -> stringResource(R.string.busy_refreshing_start)
                        state.error != null -> state.error.message()
                        outcome != null -> buildString {
                            append(stringResource(R.string.card_refresh_done, outcome.updated))
                            if (outcome.notFound.isNotEmpty()) {
                                append(' ').append(
                                    stringResource(R.string.card_refresh_not_found, outcome.notFound.size, outcome.notFound.take(3).joinToString(", ")),
                                )
                            }
                            if (outcome.rulingsFailed > 0) {
                                append(' ').append(stringResource(R.string.card_refresh_rulings_failed, outcome.rulingsFailed))
                            }
                        }
                        else -> stringResource(R.string.settings_update_cards_description)
                    },
                )
                if (state.isRunning) {
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress.done.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        trailingContent = {
            if (state.isRunning) {
                TertiaryButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

/** A thank-you for the app: opens the tips page in the browser. */
@Composable
private fun CoffeeButton() {
    val uriHandler = LocalUriHandler.current
    Surface(
        onClick = { runCatching { uriHandler.openUri(TIPS_URL) } },
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.m)
            .testTag(SettingsTestTags.COFFEE)
            .semantics { role = Role.Button },
        shape = MaterialTheme.shapes.large,
        color = CoffeePalette.latte,
        contentColor = CoffeePalette.espresso,
    ) {
        Row(
            modifier = Modifier.padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Box(
                modifier = Modifier.size(48.dp).background(CoffeePalette.cream, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_coffee_cup), contentDescription = null, modifier = Modifier.size(30.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(R.string.settings_coffee_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.settings_coffee_description), style = MaterialTheme.typography.bodyMedium)
            }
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
        SettingsContent(
            AppTheme.MOXFIELD,
            onNavigateBack = {},
            onOpenAppearance = {},
            onOpenAiSettings = {},
            onOpenMetagame = {},
            onOpenBackup = {},
            storage = StorageUiState(info = AppStorageInfo(cardImagesBytes = 12_800, databaseBytes = 2_500_000)),
        )
    }
}
