package ru.nyxsed.combobreaker.feature.wishlist

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSearchField
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.wishlist.WishlistText
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.WishlistChange
import ru.nyxsed.combobreaker.core.model.WishlistChanges
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import ru.nyxsed.combobreaker.core.ui.copyToClipboard
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.decks.card.PriceRangeLine
import java.text.NumberFormat

object WishlistTestTags {
    const val LIST = "wishlist_list"
    const val SEARCH = "wishlist_search"
    const val REFRESH = "wishlist_refresh"
    const val EDIT = "wishlist_edit"
    const val EDIT_MODE_TEXT = "wishlist_mode_text"
    const val EDIT_MODE_MOXFIELD = "wishlist_mode_moxfield"
    const val TEXT_FIELD = "wishlist_text_field"
    const val TEXT_COPY = "wishlist_text_copy"
    const val TEXT_REPLACE = "wishlist_text_replace"
    const val LINK_FIELD = "wishlist_link_field"
    const val LINK_CONNECT = "wishlist_link_connect"
    const val LINK_UNLINK = "wishlist_link_unlink"
    const val PRICES = "wishlist_prices"
    const val MANUAL_BANNER = "wishlist_manual_banner"
    const val MANUAL_DIALOG = "wishlist_manual_dialog"
    const val MANUAL_COPY = "wishlist_manual_copy"
    const val MANUAL_EDIT = "wishlist_manual_edit"
    const val MANUAL_REFRESH = "wishlist_manual_refresh"
    const val MANUAL_OVERWRITE = "wishlist_manual_overwrite"
    const val HISTORY_DIALOG = "wishlist_history_dialog"
    fun item(name: String) = "wishlist_item_$name"
    fun history(name: String) = "wishlist_history_$name"
}

data class WishlistActions(
    val onNavigateBack: () -> Unit = {},
    val onOpenCard: (cardName: String) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onReplace: (List<WishlistItem>) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onOverwriteFromMoxfield: () -> Unit = {},
    val onRefreshPrices: () -> Unit = {},
    val onStopPrices: () -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onUnlink: () -> Unit = {},
    val onErrorShown: () -> Unit = {},
    val onLinkErrorShown: () -> Unit = {},
    val onOpenPriceHistory: (cardName: String) -> Unit = {},
    val onDismissPriceHistory: () -> Unit = {},
)

@Composable
fun WishlistScreen(
    onNavigateBack: () -> Unit,
    onOpenCard: (cardName: String) -> Unit,
    viewModel: WishlistViewModel = hiltViewModel(),
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val source by viewModel.source.collectAsStateWithLifecycle()
    val changes by viewModel.changes.collectAsStateWithLifecycle()
    val prices by viewModel.prices.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val linkError by viewModel.linkError.collectAsStateWithLifecycle()
    val updatingPrices by viewModel.updatingPrices.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val linking by viewModel.linking.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onOpened() }
    WishlistContent(
        items = items,
        prices = prices,
        source = source,
        changes = changes,
        query = query,
        error = error,
        linkError = linkError,
        isUpdatingPrices = updatingPrices,
        isRefreshing = refreshing,
        isLinking = linking,
        history = history,
        actions = WishlistActions(
            onNavigateBack = onNavigateBack,
            onOpenCard = onOpenCard,
            onQueryChange = viewModel::onQueryChange,
            onReplace = viewModel::onReplace,
            onRefresh = viewModel::onRefresh,
            onOverwriteFromMoxfield = viewModel::onOverwriteFromMoxfield,
            onRefreshPrices = viewModel::onRefreshPrices,
            onStopPrices = viewModel::onStopPrices,
            onLink = viewModel::onLink,
            onUnlink = viewModel::onUnlink,
            onErrorShown = viewModel::onErrorShown,
            onLinkErrorShown = viewModel::onLinkErrorShown,
            onOpenPriceHistory = viewModel::onShowPriceHistory,
            onDismissPriceHistory = viewModel::onDismissPriceHistory,
        ),
    )
}

/** Shows a toast for every copy that reached the wish list. */
@Composable
fun WishlistAddedToast(viewModel: WishlistViewModel) {
    val context = LocalContext.current
    val resources = LocalResources.current
    LaunchedEffect(viewModel, resources) {
        viewModel.added.collect { cardName ->
            Toast.makeText(context, resources.getString(R.string.wishlist_added, cardName), Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun WishlistContent(
    items: List<WishlistItem>,
    error: AppError?,
    actions: WishlistActions,
    prices: Map<String, CardPriceRanges> = emptyMap(),
    source: WishlistSource? = null,
    changes: WishlistChanges = WishlistChanges(),
    query: String = "",
    linkError: AppError? = null,
    isUpdatingPrices: Boolean = false,
    isRefreshing: Boolean = false,
    isLinking: Boolean = false,
    history: PriceHistoryUi? = null,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            actions.onErrorShown()
        }
    }
    val updatingText = stringResource(R.string.wishlist_updating_prices)
    val stopText = stringResource(R.string.action_stop)
    LaunchedEffect(isUpdatingPrices) {
        if (isUpdatingPrices) {
            val result = snackbarHostState.showSnackbar(
                message = updatingText,
                actionLabel = stopText,
                duration = SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) actions.onStopPrices()
        } else {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }
    var isEditShown by rememberSaveable { mutableStateOf(false) }
    var isChangesShown by rememberSaveable { mutableStateOf(false) }
    history?.let { WishlistPriceHistoryDialog(it, actions.onDismissPriceHistory) }
    val copyLabel = stringResource(R.string.wishlist_changes_copy_label)
    if (isChangesShown && source != null && !changes.isEmpty) {
        WishlistChangesDialog(
            changes = changes,
            onCopy = {
                context.copyToClipboard(
                    copyLabel,
                    (changes.added + changes.removed).joinToString("\n") { it.name },
                )
            },
            onEdit = {
                isChangesShown = false
                context.openUrl(source.editUrl)
            },
            onRefresh = {
                isChangesShown = false
                actions.onRefresh()
            },
            onOverwrite = {
                isChangesShown = false
                actions.onOverwriteFromMoxfield()
            },
            onDismiss = { isChangesShown = false },
        )
    }
    if (isEditShown) {
        WishlistEditDialog(
            items = items,
            source = source,
            linkError = linkError,
            isLinking = isLinking,
            isUpdatingPrices = isUpdatingPrices,
            onReplace = {
                actions.onReplace(it)
                isEditShown = false
            },
            onLink = actions.onLink,
            onUnlink = actions.onUnlink,
            onRefreshPrices = actions.onRefreshPrices,
            onStopPrices = actions.onStopPrices,
            onErrorShown = actions.onLinkErrorShown,
            onDismiss = { isEditShown = false },
        )
    }
    val filtered = remember(items, query) {
        if (query.isBlank()) {
            items
        } else {
            val needle = CardNames.normalize(query)
            items.filter { CardNames.normalize(it.name).contains(needle) }
        }
    }
    ScreenScaffold(
        title = stringResource(R.string.wishlist_title),
        onNavigateBack = actions.onNavigateBack,
        actions = {
            ThemedIconButton(
                onClick = actions.onRefresh,
                enabled = !isRefreshing && !isUpdatingPrices,
                modifier = Modifier.testTag(WishlistTestTags.REFRESH),
            ) {
                if (isRefreshing || isUpdatingPrices) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.wishlist_refresh))
                }
            }
            ThemedIconButton(
                onClick = { isEditShown = true },
                modifier = Modifier.testTag(WishlistTestTags.EDIT),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.wishlist_edit))
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (items.isEmpty() && source == null) {
            EmptyState(
                title = stringResource(R.string.wishlist_empty_title),
                message = stringResource(R.string.wishlist_empty_message),
                icon = Icons.Filled.ShoppingCart,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                if (source != null) {
                    SourceRow(source, isRefreshing)
                    if (!changes.isEmpty) {
                        ManualItemsBanner(
                            changes = changes,
                            onClick = { isChangesShown = true },
                        )
                    }
                }
                if (items.isEmpty()) {
                    EmptyState(
                        title = stringResource(R.string.wishlist_empty_title),
                        message = stringResource(R.string.wishlist_link_empty_message),
                        icon = Icons.Filled.ShoppingCart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                } else {
                    ThemedSearchField(
                        query = query,
                        onQueryChange = actions.onQueryChange,
                        placeholder = stringResource(R.string.wishlist_search),
                        clearDescription = stringResource(R.string.wishlist_search_clear),
                        modifier = Modifier
                            .padding(horizontal = Spacing.m)
                            .padding(top = Spacing.xs)
                            .testTag(WishlistTestTags.SEARCH),
                    )
                }
                if (items.isNotEmpty()) {
                    if (filtered.isEmpty() && query.isNotBlank()) {
                        EmptyState(
                            title = "",
                            message = stringResource(R.string.wishlist_no_matches),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    } else {
                        LazyColumn(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag(WishlistTestTags.LIST),
                        ) {
                            items(filtered, key = { it.name }) { item ->
                                WishlistRow(item, prices[CardNames.identityKey(item.name)], actions)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The linked Moxfield list and when it was last read. */
@Composable
private fun SourceRow(source: WishlistSource, isRefreshing: Boolean) {
    Column(Modifier.padding(horizontal = Spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                source.name ?: stringResource(R.string.wishlist_link_moxfield),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.wishlist_source_synced, source.lastSyncedAt.formatAsLocalDateTime()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isRefreshing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

/** What the app changed compared with Moxfield; a tap shows the cards and the actions. */
@Composable
private fun ManualItemsBanner(changes: WishlistChanges, onClick: () -> Unit) {
    val added = changes.added.size
    val removed = changes.removed.size
    val text = when {
        added > 0 && removed > 0 -> stringResource(R.string.wishlist_manual_banner_both, added, removed)
        added > 0 -> stringResource(R.string.wishlist_manual_banner_added, added)
        else -> stringResource(R.string.wishlist_manual_banner_removed, removed)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs)
            .testTag(WishlistTestTags.MANUAL_BANNER),
    )
}

/** Lists the cards added to or removed from the linked Moxfield list, with the Moxfield actions. */
@Composable
private fun WishlistChangesDialog(
    changes: WishlistChanges,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    onOverwrite: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(WishlistTestTags.MANUAL_DIALOG),
        title = { Text(stringResource(R.string.wishlist_changes_title)) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                if (changes.added.isNotEmpty()) {
                    Text(
                        stringResource(R.string.wishlist_changes_added),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    changes.added.forEach { change ->
                        ChangeLine(change, isAdded = true)
                    }
                }
                if (changes.removed.isNotEmpty()) {
                    Text(
                        stringResource(R.string.wishlist_changes_removed),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    changes.removed.forEach { change ->
                        ChangeLine(change, isAdded = false)
                    }
                }
                TertiaryButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(WishlistTestTags.MANUAL_COPY),
                ) {
                    Text(stringResource(R.string.wishlist_changes_copy))
                }
                TertiaryButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(WishlistTestTags.MANUAL_EDIT),
                ) {
                    Text(stringResource(R.string.wishlist_changes_edit))
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    TertiaryButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(WishlistTestTags.MANUAL_REFRESH),
                    ) {
                        Text(stringResource(R.string.wishlist_link_refresh))
                    }
                    TertiaryButton(
                        onClick = onOverwrite,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(WishlistTestTags.MANUAL_OVERWRITE),
                    ) {
                        Text(stringResource(R.string.wishlist_changes_overwrite))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.wishlist_changes_close))
            }
        },
    )
}

@Composable
private fun ChangeLine(change: WishlistChange, isAdded: Boolean) {
    val text = if (isAdded) {
        stringResource(R.string.wishlist_change_added, change.name, change.copies)
    } else {
        stringResource(R.string.wishlist_change_removed, change.name, change.copies)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** Text or Moxfield, the link of the latter, and the TOPdeck price update. */
@Composable
private fun WishlistEditDialog(
    items: List<WishlistItem>,
    source: WishlistSource?,
    linkError: AppError?,
    isLinking: Boolean,
    isUpdatingPrices: Boolean,
    onReplace: (List<WishlistItem>) -> Unit,
    onLink: (String) -> Unit,
    onUnlink: () -> Unit,
    onRefreshPrices: () -> Unit,
    onStopPrices: () -> Unit,
    onErrorShown: () -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(if (source != null) WishlistEditMode.MOXFIELD else WishlistEditMode.TEXT) }
    var link by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(source?.publicId) {
        if (source != null) mode = WishlistEditMode.MOXFIELD
    }
    val errorText = linkError?.let { stringResource(it.messageRes()) }
    val context = LocalContext.current
    val listTitle = stringResource(R.string.wishlist_title)
    var text by rememberSaveable(items) { mutableStateOf(WishlistText.format(items)) }
    val parsedText = remember(text) { WishlistText.parse(text) }
    AlertDialog(
        onDismissRequest = {
            onErrorShown()
            onDismiss()
        },
        title = { Text(stringResource(R.string.wishlist_edit_title)) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                ThemedSegmentedControl(
                    options = WishlistEditMode.entries,
                    selected = mode,
                    label = { mode -> stringResource(mode.labelRes) },
                    onSelected = { mode = it },
                    testTag = { mode ->
                        if (mode == WishlistEditMode.TEXT) WishlistTestTags.EDIT_MODE_TEXT else WishlistTestTags.EDIT_MODE_MOXFIELD
                    },
                )
                when (mode) {
                    WishlistEditMode.TEXT -> {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            supportingText = { Text(stringResource(R.string.wishlist_text_hint)) },
                            isError = parsedText.unrecognizedLines.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .testTag(WishlistTestTags.TEXT_FIELD),
                        )
                        if (source != null) {
                            Text(
                                stringResource(R.string.wishlist_text_unlink_warning),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (parsedText.unrecognizedLines.isNotEmpty()) {
                            Text(
                                stringResource(
                                    R.string.wishlist_text_unrecognized,
                                    parsedText.unrecognizedLines.take(3).joinToString("\n"),
                                ),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    WishlistEditMode.MOXFIELD -> {
                        if (source == null) {
                            OutlinedTextField(
                                value = link,
                                onValueChange = { link = it },
                                label = { Text(stringResource(R.string.wishlist_link_field)) },
                                supportingText = { Text(stringResource(R.string.wishlist_link_hint)) },
                                singleLine = true,
                                isError = errorText != null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(WishlistTestTags.LINK_FIELD),
                            )
                            if (errorText != null) {
                                Text(
                                    errorText,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        } else {
                            Text(
                                source.name ?: stringResource(R.string.wishlist_link_moxfield),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                source.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(R.string.wishlist_link_hint_connected),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                TertiaryButton(
                    onClick = if (isUpdatingPrices) onStopPrices else onRefreshPrices,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(WishlistTestTags.PRICES),
                ) {
                    Text(
                        stringResource(
                            if (isUpdatingPrices) R.string.wishlist_prices_stop else R.string.wishlist_prices_button,
                        ),
                    )
                }
                if (isUpdatingPrices) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            when {
                mode == WishlistEditMode.TEXT -> TextButton(
                    onClick = {
                        onReplace(parsedText.items)
                        onDismiss()
                    },
                    enabled = parsedText.unrecognizedLines.isEmpty(),
                    modifier = Modifier.testTag(WishlistTestTags.TEXT_REPLACE),
                ) {
                    Text(stringResource(R.string.wishlist_text_replace))
                }
                source == null -> TextButton(
                    onClick = { onLink(link) },
                    enabled = link.isNotBlank() && !isLinking,
                    modifier = Modifier.testTag(WishlistTestTags.LINK_CONNECT),
                ) {
                    if (isLinking) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.wishlist_link_connect))
                    }
                }
                else -> TextButton(
                    onClick = {
                        onUnlink()
                        onErrorShown()
                    },
                    modifier = Modifier.testTag(WishlistTestTags.LINK_UNLINK),
                ) {
                    Text(stringResource(R.string.wishlist_link_unlink), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            Row {
                if (mode == WishlistEditMode.TEXT) {
                    TextButton(
                        onClick = { context.copyToClipboard(listTitle, text) },
                        modifier = Modifier.testTag(WishlistTestTags.TEXT_COPY),
                    ) {
                        Text(stringResource(R.string.wishlist_text_copy))
                    }
                }
                TextButton(onClick = {
                    onErrorShown()
                    onDismiss()
                }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        },
    )
}

private enum class WishlistEditMode(val labelRes: Int) {
    TEXT(R.string.wishlist_mode_text),
    MOXFIELD(R.string.wishlist_mode_moxfield),
}

private fun android.content.Context.openUrl(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    runCatching { startActivity(intent) }
}

/** A card of the list: quantity at the name, the saved TOPdeck range at the end. */
@Composable
private fun WishlistRow(item: WishlistItem, ranges: CardPriceRanges?, actions: WishlistActions) {
    val openLabel = stringResource(R.string.wishlist_open_card)
    val historyLabel = stringResource(R.string.wishlist_price_history_open)
    CardListItem(
        cardName = item.name,
        imageUrls = rememberCardImageUrls(item.name, CardPrinting.Unknown),
        headline = "${item.quantity} × ${item.name}",
        headlineMaxLines = 2,
        modifier = Modifier
            .clickable(onClickLabel = openLabel) { actions.onOpenCard(item.name) }
            .testTag(WishlistTestTags.item(item.name)),
        trailingContent = ranges?.let {
            {
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .clickable(onClickLabel = historyLabel) { actions.onOpenPriceHistory(item.name) }
                        .testTag(WishlistTestTags.history(item.name)),
                ) {
                    PriceRangeLine(
                        ranges = it,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    it.bestOffer?.let { offer ->
                        Text(
                            stringResource(R.string.wishlist_min_price, formatPrice(offer.price)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        historyLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
    )
}

/** Saved price ranges of one wish list card, newest first. */
@Composable
private fun WishlistPriceHistoryDialog(history: PriceHistoryUi, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(WishlistTestTags.HISTORY_DIALOG),
        title = { Text(stringResource(R.string.wishlist_price_history_title, history.cardName)) },
        text = {
            if (history.points.isEmpty()) {
                Text(stringResource(R.string.wishlist_price_history_empty))
            } else {
                Column(
                    Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    history.points.forEach { point ->
                        Column {
                            Text(
                                point.recordedAt.formatAsLocalDateTime(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            PriceRangeLine(
                                ranges = point.ranges,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            point.ranges.bestOffer?.let { offer ->
                                val url = offer.url?.takeIf { it.startsWith("https://") }
                                val text = buildString {
                                    append(
                                        stringResource(
                                            R.string.wishlist_best_offer_line,
                                            formatPrice(offer.price),
                                        ),
                                    )
                                    offer.seller?.takeIf { it.isNotBlank() }?.let {
                                        append(stringResource(R.string.wishlist_notice_seller, it))
                                    }
                                }
                                Text(
                                    text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = if (url != null) {
                                        Modifier.clickable { uriHandler.openUri(url) }
                                    } else {
                                        Modifier
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.wishlist_changes_close))
            }
        },
    )
}

private fun formatPrice(value: Int): String = NumberFormat.getIntegerInstance().format(value)

@Preview(showBackground = true)
@Composable
private fun WishlistPreview() {
    ComboBreakerTheme {
        WishlistContent(
            items = listOf(WishlistItem("Sol Ring", 1), WishlistItem("Arcane Signet", 3)),
            error = null,
            actions = WishlistActions(),
        )
    }
}
