package ru.nyxsed.combobreaker.feature.decks.card

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.InfoCard
import ru.nyxsed.combobreaker.core.designsystem.theme.PricePalette
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.price.CardPrices
import ru.nyxsed.combobreaker.core.model.PriceGroup
import ru.nyxsed.combobreaker.core.model.PriceSection
import ru.nyxsed.combobreaker.core.ui.message
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object CardPricesTestTags {
    const val FIND = "card_prices_find"
    const val RESULT = "card_prices_result"
    const val GROUP = "card_prices_group"
    const val ERROR = "card_prices_error"
    const val LIST = "card_prices_list"
}

/** The button that looks the card up in the shop and, once asked, its prices grouped by set and finish. */
@Composable
internal fun CardPricesBlock(state: CardPricesState, onFind: () -> Unit) {
    val isSearching = state is CardPricesState.Loading
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        TopdeckButton(state, onFind)
        when (state) {
            is CardPricesState.Loaded -> PricesResult(state.prices)
            is CardPricesState.Failed -> Text(
                state.error.message(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(CardPricesTestTags.ERROR),
            )
            CardPricesState.Idle, CardPricesState.Loading -> Unit
        }
    }
}

/**
 * The search button in the colors of the shop: its logo on the color of its header. What the
 * press does is told by the description, and a running search by the spinner.
 */
@Composable
private fun TopdeckButton(state: CardPricesState, onFind: () -> Unit) {
    val isSearching = state is CardPricesState.Loading
    val description = stringResource(
        when {
            isSearching -> R.string.card_prices_searching
            state is CardPricesState.Idle -> R.string.card_prices_find
            else -> R.string.card_prices_refresh
        },
    )
    Button(
        onClick = onFind,
        enabled = !isSearching,
        shape = MaterialTheme.shapes.small,
        // The logo is drawn for this color, so it stays while the search runs.
        colors = ButtonDefaults.buttonColors(
            containerColor = PricePalette.topdeckHeader,
            disabledContainerColor = PricePalette.topdeckHeader,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(CardPricesTestTags.FIND),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.ic_topdeck_logo),
                contentDescription = description,
                modifier = Modifier.height(28.dp),
            )
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.CenterEnd).size(20.dp),
                    color = PricePalette.onTopdeckHeader,
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

/** The rainbow of a foil card, running across the text. */
@Composable
private fun foilBrush(): Brush {
    val colors = if (MaterialTheme.tokens.isDark) PricePalette.foilOnDark else PricePalette.foilOnLight
    val width = with(LocalDensity.current) { 220.dp.toPx() }
    val shift by rememberInfiniteTransition(label = "foil").animateFloat(
        initialValue = 0f,
        targetValue = width,
        animationSpec = infiniteRepeatable(tween(durationMillis = 3_000, easing = LinearEasing)),
        label = "foil shift",
    )
    return Brush.linearGradient(
        colors,
        start = Offset(shift, 0f),
        end = Offset(shift + width, 0f),
        tileMode = TileMode.Repeated,
    )
}

@Composable
private fun PricesResult(prices: CardPrices) {
    val since = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(prices.soldSince)
    InfoCard(Modifier.fillMaxWidth().testTag(CardPricesTestTags.RESULT)) {
        Column(
            Modifier.padding(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            if (prices.setsGuessed) {
                Text(
                    stringResource(R.string.card_prices_sets_guessed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.tokens.colors.textSecondary,
                )
            }
            PriceBlock(
                stringResource(R.string.card_prices_offers),
                prices.offersUrl,
                prices.offers,
                R.string.card_prices_offers_none,
            )
            PriceBlock(
                stringResource(R.string.card_prices_sales, since),
                prices.salesUrl,
                prices.sales,
                R.string.card_prices_sales_none,
            )
            Text(
                stringResource(R.string.card_prices_source, prices.shopName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun PriceBlock(title: String, url: String, section: AppResult<PriceSection>, @StringRes emptyRes: Int) {
    val tokens = MaterialTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .opensPage(url)
                .testTag(CardPricesTestTags.LIST)
                .semantics { heading() },
        )
        when (section) {
            is AppResult.Failure -> Text(
                section.error.message(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            is AppResult.Success -> {
                if (section.data.groups.isEmpty()) {
                    Text(stringResource(emptyRes), style = MaterialTheme.typography.bodyMedium, color = tokens.colors.textSecondary)
                }
                section.data.groups.forEach { PriceGroupRow(it) }
                if (section.data.isIncomplete) {
                    Text(
                        stringResource(R.string.card_prices_sales_incomplete),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PriceGroupRow(group: PriceGroup) {
    val tokens = MaterialTheme.tokens
    // A guessed set has no name besides its code.
    val set = group.set?.let {
        val code = it.code.uppercase()
        if (it.name == code) code else stringResource(R.string.card_prices_set, code, it.name)
    }
        ?: stringResource(R.string.card_prices_unknown_set)
    val finish = stringResource(if (group.isFoil) R.string.card_prices_foil else R.string.card_prices_nonfoil)
    val link = group.cheapestUrl
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (link != null) Modifier.opensPage(link) else Modifier)
            .testTag(CardPricesTestTags.GROUP),
    ) {
        val title = stringResource(R.string.card_prices_group_title, set, finish)
        if (group.isFoil) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(brush = foilBrush(), fontWeight = FontWeight.Bold))
        } else {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (link != null) MaterialTheme.colorScheme.primary else tokens.colors.textPrimary,
            )
        }
        Text(
            stringResource(
                R.string.card_prices_figures,
                group.count,
                rubles(group.min),
                rubles(group.average),
                rubles(group.max),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
        )
    }
}

/** A press opens the page in the browser. */
@Composable
private fun Modifier.opensPage(url: String): Modifier {
    val uriHandler = LocalUriHandler.current
    // A device without a browser only does nothing.
    return clickable(role = Role.Button) { runCatching { uriHandler.openUri(url) } }
        .minimumInteractiveComponentSize()
}

@Composable
private fun rubles(amount: Int): String =
    stringResource(R.string.card_prices_rubles, NumberFormat.getIntegerInstance().format(amount))
