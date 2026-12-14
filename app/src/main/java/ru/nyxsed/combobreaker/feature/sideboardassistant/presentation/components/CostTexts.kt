package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostCurrency
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostDisplay
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostEstimate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ModelTariffs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestCost
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.TokenRates
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import java.util.Locale

/**
 * An amount in the chosen currency; in dollars while the rouble has no rate. Single requests cost
 * fractions of a cent, so dollars keep four digits.
 */
internal fun formatMoney(usd: Double, display: CostDisplay, isPrice: Boolean = false): String {
    val rate = display.rubPerUsd.takeIf { display.currency == CostCurrency.RUB }
    val value = if (rate == null) usd else usd * rate
    val digits = if (rate != null || isPrice || value >= 1) 2 else 4
    // A price per million tokens may be a fraction of a cent too.
    val shownDigits = if (isPrice && value > 0 && value < 0.01) 3 else digits
    val smallest = if (shownDigits == 4) 0.0001 else if (shownDigits == 3) 0.001 else 0.01
    val isTiny = value > 0 && value < smallest
    val number = String.format(Locale.US, "%.${shownDigits}f", if (isTiny) smallest else value)
    val amount = if (rate == null) "$$number" else "$number ₽"
    return if (isTiny) "<$amount" else amount
}

private fun isRateMissing(display: CostDisplay) =
    display.currency == CostCurrency.RUB && display.rubPerUsd == null

/** The price per million tokens, if the app knows it. */
@Composable
fun modelPrice(provider: AIProviderType, model: LLMModel, display: CostDisplay): String? {
    val tariff = ModelTariffs.of(provider, model) ?: return null

    @Composable
    fun rates(rates: TokenRates) = stringResource(
        R.string.ai_model_price,
        formatMoney(rates.input, display, isPrice = true),
        formatMoney(rates.output, display, isPrice = true),
    )
    val peak = tariff.peak ?: return rates(tariff.regular)
    return stringResource(R.string.ai_model_price_peak, rates(tariff.regular), rates(peak))
}

/** What the requests to be confirmed may cost. */
@Composable
fun costEstimateText(
    estimate: CostEstimate?,
    display: CostDisplay,
    webSearch: Boolean,
    provider: AIProviderType?,
): String {
    if (estimate == null) return stringResource(R.string.ai_cost_unknown)
    val lines = mutableListOf(
        pluralStringResource(
            R.plurals.ai_cost_estimate_input,
            estimate.inputTokens,
            formatMoney(estimate.inputUsd, display),
            estimate.inputTokens,
        ),
        pluralStringResource(
            R.plurals.ai_cost_estimate_output,
            estimate.maxOutputTokens,
            formatMoney(estimate.maxOutputUsd, display),
            estimate.maxOutputTokens,
        ),
        stringResource(R.string.ai_cost_estimate_total, formatMoney(estimate.maxTotalUsd, display)),
    )
    estimate.peakChangesAt?.let {
        lines += stringResource(
            if (estimate.isPeak) R.string.ai_cost_peak_now else R.string.ai_cost_regular_now,
            it.formatAsLocalDateTime(),
        )
        lines += stringResource(R.string.ai_cost_deepseek_note, ModelTariffs.DEEPSEEK_CHECKED)
    }
    if (webSearch) {
        // DeepSeek bills what its search finds as input tokens, so the total above is no ceiling.
        val isDeepSeek = provider == AIProviderType.DEEPSEEK
        lines += stringResource(
            if (isDeepSeek) R.string.ai_cost_deepseek_search else R.string.ai_cost_without_search,
        )
    }
    if (isRateMissing(display)) lines += stringResource(R.string.ai_cost_no_rate)
    return lines.joinToString("\n")
}

/** What a finished request cost. */
@Composable
fun requestCostText(cost: RequestCost, display: CostDisplay): String {
    val lines = mutableListOf(
        stringResource(
            R.string.ai_cost_actual,
            formatMoney(cost.usd, display),
            cost.usage.inputTokens,
            cost.usage.cachedInputTokens,
            cost.usage.outputTokens,
        ),
    )
    if (cost.isPeak) lines += stringResource(R.string.ai_cost_actual_peak)
    if (isRateMissing(display)) lines += stringResource(R.string.ai_cost_no_rate)
    return lines.joinToString("\n")
}
