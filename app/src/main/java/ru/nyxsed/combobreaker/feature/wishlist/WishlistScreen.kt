package ru.nyxsed.combobreaker.feature.wishlist

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.PricePalette
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.wishlist.WishlistText
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.ui.copyToClipboard
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls

object WishlistTestTags {
    const val LIST = "wishlist_list"
    const val UPDATE_PRICES = "wishlist_update_prices"
    const val EDIT_TEXT = "wishlist_edit_text"
    const val TEXT_FIELD = "wishlist_text_field"
    const val TEXT_COPY = "wishlist_text_copy"
    const val TEXT_REPLACE = "wishlist_text_replace"
    fun item(name: String) = "wishlist_item_$name"
    fun less(name: String) = "wishlist_less_$name"
    fun more(name: String) = "wishlist_more_$name"
}

data class WishlistActions(
    val onNavigateBack: () -> Unit = {},
    val onOpenCard: (cardName: String) -> Unit = {},
    val onMore: (WishlistItem) -> Unit = {},
    val onLess: (WishlistItem) -> Unit = {},
    val onUpdatePrices: () -> Unit = {},
    val onReplace: (List<WishlistItem>) -> Unit = {},
    val onErrorShown: () -> Unit = {},
)

@Composable
fun WishlistScreen(
    onNavigateBack: () -> Unit,
    onOpenCard: (cardName: String) -> Unit,
    viewModel: WishlistViewModel = hiltViewModel(),
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val updatingPrices by viewModel.updatingPrices.collectAsStateWithLifecycle()
    WishlistContent(
        items = items,
        error = error,
        isUpdatingPrices = updatingPrices,
        actions = WishlistActions(
            onNavigateBack = onNavigateBack,
            onOpenCard = onOpenCard,
            onMore = viewModel::onMore,
            onLess = viewModel::onLess,
            onUpdatePrices = viewModel::onUpdatePrices,
            onReplace = viewModel::onReplace,
            onErrorShown = viewModel::onErrorShown,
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
    isUpdatingPrices: Boolean = false,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            actions.onErrorShown()
        }
    }
    var isTextShown by rememberSaveable { mutableStateOf(false) }
    if (isTextShown) {
        WishlistTextDialog(
            items = items,
            onReplace = {
                actions.onReplace(it)
                isTextShown = false
            },
            onDismiss = { isTextShown = false },
        )
    }
    ScreenScaffold(
        title = stringResource(R.string.wishlist_title),
        onNavigateBack = actions.onNavigateBack,
        actions = {
            ThemedIconButton(
                onClick = { isTextShown = true },
                modifier = Modifier.testTag(WishlistTestTags.EDIT_TEXT),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.wishlist_edit_text))
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (items.isEmpty()) {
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
                UpdatePricesButton(
                    isUpdating = isUpdatingPrices,
                    onUpdate = actions.onUpdatePrices,
                )
                LazyColumn(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag(WishlistTestTags.LIST),
                ) {
                    items(items, key = { it.name }) { item -> WishlistRow(item, actions) }
                }
            }
        }
    }
}

/** The whole list as text: it can be copied out, or edited and put in place of the list. */
@Composable
private fun WishlistTextDialog(
    items: List<WishlistItem>,
    onReplace: (List<WishlistItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val label = stringResource(R.string.wishlist_title)
    var text by rememberSaveable { mutableStateOf(WishlistText.format(items)) }
    val parsed = remember(text) { WishlistText.parse(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wishlist_text_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    supportingText = {
                        Text(stringResource(R.string.wishlist_text_hint))
                    },
                    isError = parsed.unrecognizedLines.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .testTag(WishlistTestTags.TEXT_FIELD),
                )
                if (parsed.unrecognizedLines.isNotEmpty()) {
                    Text(
                        stringResource(
                            R.string.wishlist_text_unrecognized,
                            parsed.unrecognizedLines.take(3).joinToString("\n"),
                        ),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            // An unread line would be a card lost from the list, so nothing is replaced until all are read.
            TextButton(
                onClick = { onReplace(parsed.items) },
                enabled = parsed.unrecognizedLines.isEmpty(),
                modifier = Modifier.testTag(WishlistTestTags.TEXT_REPLACE),
            ) {
                Text(stringResource(R.string.wishlist_text_replace))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
                TextButton(
                    onClick = { context.copyToClipboard(label, text) },
                    modifier = Modifier.testTag(WishlistTestTags.TEXT_COPY),
                ) {
                    Text(stringResource(R.string.wishlist_text_copy))
                }
            }
        },
    )
}

/**
 * Asks the shop for the prices of the whole list: its logo on the color of its header, like the
 * price search of a card. The spinner shows that the cards are being asked one by one.
 */
@Composable
private fun UpdatePricesButton(isUpdating: Boolean, onUpdate: () -> Unit) {
    Button(
        onClick = onUpdate,
        enabled = !isUpdating,
        colors = ButtonDefaults.buttonColors(
            containerColor = PricePalette.topdeckHeader,
            disabledContainerColor = PricePalette.topdeckHeader,
            contentColor = PricePalette.onTopdeckHeader,
            disabledContentColor = PricePalette.onTopdeckHeader,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = Spacing.s)
            .testTag(WishlistTestTags.UPDATE_PRICES),
    ) {
        if (isUpdating) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = PricePalette.onTopdeckHeader,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                painterResource(R.drawable.ic_topdeck_logo),
                contentDescription = null,
                modifier = Modifier.height(20.dp),
            )
        }
        Spacer(Modifier.width(Spacing.s))
        Text(
            stringResource(
                if (isUpdating) R.string.wishlist_updating_prices else R.string.wishlist_update_prices,
            ),
        )
    }
}

/** A card of the list, as in every list of cards: a picture, the name, and its number of copies. */
@Composable
private fun WishlistRow(item: WishlistItem, actions: WishlistActions) {
    val openLabel = stringResource(R.string.wishlist_open_card)
    val lessLabel = stringResource(R.string.wishlist_less_copies)
    CardListItem(
        cardName = item.name,
        imageUrls = rememberCardImageUrls(item.name, CardPrinting.Unknown),
        headline = item.name,
        headlineMaxLines = 2,
        modifier = Modifier
            .clickable(onClickLabel = openLabel) { actions.onOpenCard(item.name) }
            .testTag(WishlistTestTags.item(item.name)),
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ThemedIconButton(
                    onClick = { actions.onLess(item) },
                    modifier = Modifier.testTag(WishlistTestTags.less(item.name)),
                ) {
                    Text(
                        "−",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { contentDescription = lessLabel },
                    )
                }
                Text(
                    item.quantity.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    // One width for any quantity keeps the names and the buttons in a column.
                    modifier = Modifier.widthIn(min = 20.dp),
                )
                ThemedIconButton(
                    onClick = { actions.onMore(item) },
                    modifier = Modifier.testTag(WishlistTestTags.more(item.name)),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.wishlist_more_copies))
                }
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
