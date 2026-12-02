package ru.nyxsed.combobreaker.feature.decks.card

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.InfoCard
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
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
}

/** The button that looks the card up in the shop and, once asked, its prices grouped by set and finish. */
@Composable
internal fun CardPricesBlock(state: CardPricesState, onFind: () -> Unit) {
    val isSearching = state is CardPricesState.Loading
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        SecondaryButton(
            onClick = onFind,
            enabled = !isSearching,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(CardPricesTestTags.FIND),
        ) {
            Text(
                stringResource(
                    when {
                        isSearching -> R.string.card_prices_searching
                        state is CardPricesState.Idle -> R.string.card_prices_find
                        else -> R.string.card_prices_refresh
                    },
                ),
            )
        }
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

@Composable
private fun PricesResult(prices: CardPrices) {
    val since = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(prices.soldSince)
    InfoCard(Modifier.fillMaxWidth().testTag(CardPricesTestTags.RESULT)) {
        Column(
            Modifier.padding(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            PriceBlock(stringResource(R.string.card_prices_offers), prices.offers, R.string.card_prices_offers_none)
            PriceBlock(stringResource(R.string.card_prices_sales, since), prices.sales, R.string.card_prices_sales_none)
            Text(
                stringResource(R.string.card_prices_source, prices.shopName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun PriceBlock(title: String, section: AppResult<PriceSection>, @StringRes emptyRes: Int) {
    val tokens = MaterialTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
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
    val set = group.set?.let { stringResource(R.string.card_prices_set, it.code.uppercase(), it.name) }
        ?: stringResource(R.string.card_prices_unknown_set)
    val finish = stringResource(if (group.isFoil) R.string.card_prices_foil else R.string.card_prices_nonfoil)
    Column(Modifier.testTag(CardPricesTestTags.GROUP)) {
        Text(
            stringResource(R.string.card_prices_group_title, set, finish),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textPrimary,
        )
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

@Composable
private fun rubles(amount: Int): String =
    stringResource(R.string.card_prices_rubles, NumberFormat.getIntegerInstance().format(amount))
