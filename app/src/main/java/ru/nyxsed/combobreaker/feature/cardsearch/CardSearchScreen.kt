package ru.nyxsed.combobreaker.feature.cardsearch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import ru.nyxsed.combobreaker.core.ui.message
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.decks.search.ScryfallSearchField
import ru.nyxsed.combobreaker.feature.photo.PhotoIconButton
import ru.nyxsed.combobreaker.feature.photo.PhotoState
import ru.nyxsed.combobreaker.feature.photo.PhotoStatus
import ru.nyxsed.combobreaker.feature.photo.PhotoViewModel

object CardSearchTestTags {
    const val FIELD = "card_search_field"
    const val WISHLIST = "card_search_wishlist"
    fun result(name: String) = "card_search_result_$name"
}

@Composable
fun CardSearchScreen(
    onNavigateBack: () -> Unit,
    onOpenCard: (scryfallId: String) -> Unit,
    onOpenWishlist: () -> Unit,
    viewModel: CardSearchViewModel = hiltViewModel(),
    photoViewModel: PhotoViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val photo by photoViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(photo) {
        val found = photo as? PhotoState.CardFound ?: return@LaunchedEffect
        photoViewModel.onCardOpened()
        onOpenCard(found.scryfallId)
    }
    ScreenScaffold(
        title = stringResource(R.string.card_search_title),
        onNavigateBack = onNavigateBack,
        actions = {
            ThemedIconButton(
                onClick = onOpenWishlist,
                modifier = Modifier.testTag(CardSearchTestTags.WISHLIST),
            ) {
                Icon(Icons.Filled.ShoppingCart, contentDescription = stringResource(R.string.wishlist_title))
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            ScryfallSearchField(
                query = state.query,
                onQueryChange = viewModel::onQueryChange,
                onSearch = viewModel::onSearchNow,
                modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                fieldModifier = Modifier.testTag(CardSearchTestTags.FIELD),
                extraIcon = {
                    PhotoIconButton(
                        description = stringResource(R.string.photo_search_camera),
                        onPhoto = photoViewModel::onCardPhoto,
                        enabled = photo != PhotoState.Working,
                    )
                },
            )
            PhotoStatus(photo, Modifier.padding(horizontal = Spacing.m))
            Results(state.search, onOpenCard, viewModel::onLoadMore)
        }
    }
}

@Composable
private fun Results(search: CardSearchState, onOpenCard: (String) -> Unit, onLoadMore: () -> Unit) {
    when (search) {
        CardSearchState.Idle -> Unit
        CardSearchState.Loading -> Box(Modifier.fillMaxWidth().padding(Spacing.l), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        CardSearchState.NothingFound -> Text(
            stringResource(R.string.editor_nothing_found),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(Spacing.m),
        )
        is CardSearchState.Failed -> Text(
            search.error.message(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.tokens.colors.error,
            modifier = Modifier.padding(Spacing.m),
        )
        is CardSearchState.Results -> LazyColumn(Modifier.fillMaxSize()) {
            item(key = "total") {
                Text(
                    stringResource(R.string.editor_results, search.total),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.tokens.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                )
            }
            items(search.cards, key = { it.id }) { card -> ResultRow(card, onOpenCard) }
            if (search.hasMore) {
                item(key = "more") {
                    Box(Modifier.fillMaxWidth().padding(Spacing.s), contentAlignment = Alignment.Center) {
                        if (search.isLoadingMore) {
                            CircularProgressIndicator()
                        } else {
                            TertiaryButton(onClick = onLoadMore) { Text(stringResource(R.string.editor_load_more)) }
                        }
                    }
                }
            }
        }
    }
}

/** The name of a card with its picture and cost; a tap opens the card. */
@Composable
fun ResultRow(card: ScryfallCard, onOpenCard: (String) -> Unit, modifier: Modifier = Modifier) {
    CardListItem(
        cardName = card.name,
        imageUrls = listOfNotNull(card.smallImageUrl) + rememberCardImageUrls(card.name, card.printing),
        manaCost = card.data.manaCost,
        modifier = modifier
            .clickable { onOpenCard(card.id) }
            .testTag(CardSearchTestTags.result(card.name)),
    )
}
