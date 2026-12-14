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
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import ru.nyxsed.combobreaker.core.ui.copyToClipboard
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.decks.card.PriceRangeLine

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
    fun item(name: String) = "wishlist_item_$name"
}

data class WishlistActions(
    val onNavigateBack: () -> Unit = {},
    val onOpenCard: (cardName: String) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onReplace: (List<WishlistItem>) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRefreshPrices: () -> Unit = {},
    val onStopPrices: () -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onUnlink: () -> Unit = {},
    val onErrorShown: () -> Unit = {},
    val onLinkErrorShown: () -> Unit = {},
)

@Composable
fun WishlistScreen(
    onNavigateBack: () -> Unit,
    onOpenCard: (cardName: String) -> Unit,
    viewModel: WishlistViewModel = hiltViewModel(),
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val source by viewModel.source.collectAsStateWithLifecycle()
    val prices by viewModel.prices.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val linkError by viewModel.linkError.collectAsStateWithLifecycle()
    val updatingPrices by viewModel.updatingPrices.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val linking by viewModel.linking.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onOpened() }
    WishlistManualPromptHost(viewModel)
    WishlistContent(
        items = items,
        prices = prices,
        source = source,
        query = query,
        error = error,
        linkError = linkError,
        isUpdatingPrices = updatingPrices,
        isRefreshing = refreshing,
        isLinking = linking,
        actions = WishlistActions(
            onNavigateBack = onNavigateBack,
            onOpenCard = onOpenCard,
            onQueryChange = viewModel::onQueryChange,
            onReplace = viewModel::onReplace,
            onRefresh = viewModel::onRefresh,
            onRefreshPrices = viewModel::onRefreshPrices,
            onStopPrices = viewModel::onStopPrices,
            onLink = viewModel::onLink,
            onUnlink = viewModel::onUnlink,
            onErrorShown = viewModel::onErrorShown,
            onLinkErrorShown = viewModel::onLinkErrorShown,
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

/**
 * A card added in the app while the list is linked to Moxfield: offers the Moxfield edit page.
 * Shown wherever the card can be added (the card page and the wish list itself).
 */
@Composable
fun WishlistManualPromptHost(viewModel: WishlistViewModel) {
    val prompt by viewModel.manualPrompt.collectAsStateWithLifecycle()
    prompt?.let { current ->
        ManualWishlistDialog(
            prompt = current,
            onDismiss = viewModel::onManualPromptShown,
        )
    }
}

@Composable
fun WishlistContent(
    items: List<WishlistItem>,
    error: AppError?,
    actions: WishlistActions,
    prices: Map<String, CardPriceRanges> = emptyMap(),
    source: WishlistSource? = null,
    query: String = "",
    linkError: AppError? = null,
    isUpdatingPrices: Boolean = false,
    isRefreshing: Boolean = false,
    isLinking: Boolean = false,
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
                    val manualCount = items.count { it.manual }
                    if (manualCount > 0) {
                        ManualItemsBanner(
                            count = manualCount,
                            onOpen = { context.openUrl(source.editUrl) },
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

/** Cards that exist only in the app; the user can add them to the linked Moxfield list. */
@Composable
private fun ManualItemsBanner(count: Int, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs)
            .testTag(WishlistTestTags.MANUAL_BANNER),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.wishlist_manual_banner, count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.wishlist_manual_open),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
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

/** Offers the Moxfield edit page for a card that exists only in the app. */
@Composable
private fun ManualWishlistDialog(prompt: ManualWishlistPrompt, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wishlist_manual_title)) },
        text = { Text(stringResource(R.string.wishlist_manual_message, prompt.cardName)) },
        confirmButton = {
            TextButton(onClick = {
                context.openUrl(prompt.editUrl)
                onDismiss()
            }) {
                Text(stringResource(R.string.wishlist_manual_open))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.wishlist_manual_later))
            }
        },
    )
}

private fun android.content.Context.openUrl(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    runCatching { startActivity(intent) }
}

/** A card of the list: quantity at the name, the saved TOPdeck range at the end. */
@Composable
private fun WishlistRow(item: WishlistItem, ranges: CardPriceRanges?, actions: WishlistActions) {
    val openLabel = stringResource(R.string.wishlist_open_card)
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
                PriceRangeLine(
                    ranges = it,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
    )
}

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
