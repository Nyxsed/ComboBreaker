package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/*
 * What an API request costs. Prices are in USD; another currency is only a way to show them.
 */

/** The currency costs are shown in. Stored by name: never rename. */
enum class CostCurrency { USD, RUB }

/** How the user wants to see money. */
data class CostDisplay(
    val currency: CostCurrency = CostCurrency.USD,
    /** Typed by the user; `null` until then. */
    val rubPerUsd: Double? = null,
)

/** The tokens of one request as the service counted them. */
@Serializable
data class TokenUsage(
    /** All input tokens, the cached ones included. */
    val inputTokens: Int,
    val outputTokens: Int,
    val cachedInputTokens: Int = 0,
)

/** USD per million tokens. */
data class TokenRates(val input: Double, val cachedInput: Double, val output: Double)

/** @property peak the rates of the peak hours; `null` when the price does not depend on the time. */
data class ModelTariff(val regular: TokenRates, val peak: TokenRates? = null) {
    fun ratesAt(time: Instant): TokenRates = peak?.takeIf { DeepSeekPeakHours.isPeak(time) } ?: regular
}

/**
 * DeepSeek's peak hours: 01:00–04:00 and 06:00–10:00 UTC, Monday to Friday. Chinese public
 * holidays are off-peak too, but the app has no reliable list of them, so on such a day it
 * names the higher price.
 */
object DeepSeekPeakHours {
    private val HOURS = listOf(1 until 4, 6 until 10)

    fun isPeak(time: Instant): Boolean {
        val utc = time.atZone(ZoneOffset.UTC)
        if (utc.dayOfWeek == DayOfWeek.SATURDAY || utc.dayOfWeek == DayOfWeek.SUNDAY) return false
        return HOURS.any { utc.hour in it }
    }

    /** When [isPeak] next becomes different from what it is at [time]. */
    fun nextChange(time: Instant): Instant {
        val now = isPeak(time)
        var next = time.truncatedTo(ChronoUnit.HOURS)
        do {
            next = next.plus(1, ChronoUnit.HOURS)
        } while (isPeak(next) == now)
        return next
    }
}

/**
 * The prices the app knows. DeepSeek's model list has no prices, so its table is copied from
 * https://api-docs.deepseek.com/quick_start/pricing/ as of [DEEPSEEK_CHECKED]. Other services are
 * priced only if their model list states the price.
 */
object ModelTariffs {
    const val DEEPSEEK_CHECKED = "2026-12-01"

    private val FLASH = ModelTariff(
        regular = TokenRates(input = 0.15, cachedInput = 0.003, output = 0.6),
        peak = TokenRates(input = 0.3, cachedInput = 0.006, output = 1.2),
    )
    private val PRO = ModelTariff(
        regular = TokenRates(input = 0.66, cachedInput = 0.022, output = 1.98),
        peak = TokenRates(input = 1.32, cachedInput = 0.044, output = 3.96),
    )
    private val DEEPSEEK = mapOf(
        "deepseek-flash" to FLASH,
        // Retired names that are still accepted and billed as Flash.
        "deepseek-v4-flash" to FLASH,
        "deepseek-v4-flash-vision-exp" to FLASH,
        "deepseek-v4-pro" to PRO,
    )

    fun of(provider: AIProviderType, model: LLMModel): ModelTariff? {
        if (provider == AIProviderType.DEEPSEEK) return DEEPSEEK[model.id]
        val input = model.inputPricePerMillion ?: return null
        val output = model.outputPricePerMillion ?: return null
        return ModelTariff(TokenRates(input = input, cachedInput = input, output = output))
    }
}

/** What a finished request cost by the tariff of the moment it was sent. */
@Serializable
data class RequestCost(
    val usage: TokenUsage,
    val usd: Double,
    val isPeak: Boolean = false,
)

/**
 * What requests may cost, before they are sent. The size of an answer is unknown, so only its
 * limit is priced; the input is counted as not cached.
 */
data class CostEstimate(
    val inputTokens: Int,
    /** The limit of all the answers together; reasoning counts too. */
    val maxOutputTokens: Int,
    val inputUsd: Double,
    val maxOutputUsd: Double,
    val isPeak: Boolean = false,
    /** When the peak hours begin or end; `null` if the price does not depend on the time. */
    val peakChangesAt: Instant? = null,
) {
    val maxTotalUsd: Double get() = inputUsd + maxOutputUsd
}

object AiCostCalculator {
    private const val PER_MILLION = 1_000_000.0

    /**
     * An approximate number of tokens. DeepSeek states about 0.3 per English and 0.6 per Chinese
     * character and nothing for other languages: every non-ASCII character is counted as 0.6.
     */
    fun estimateTokens(text: String): Int {
        val ascii = text.count { it.code < 128 }
        return ceil(ascii * 0.3 + (text.length - ascii) * 0.6).toInt()
    }

    fun cost(tariff: ModelTariff, usage: TokenUsage, sentAt: Instant): RequestCost {
        val rates = tariff.ratesAt(sentAt)
        val cached = usage.cachedInputTokens.coerceIn(0, usage.inputTokens)
        val usd = (
            (usage.inputTokens - cached) * rates.input +
                cached * rates.cachedInput +
                usage.outputTokens * rates.output
            ) / PER_MILLION
        return RequestCost(usage, usd, isPeak = tariff.peak != null && DeepSeekPeakHours.isPeak(sentAt))
    }

    /** @param inputs the whole text of every request. */
    fun estimate(tariff: ModelTariff, inputs: List<String>, maxOutputTokens: Int, now: Instant): CostEstimate {
        val rates = tariff.ratesAt(now)
        val inputTokens = inputs.sumOf(::estimateTokens)
        val outputTokens = maxOutputTokens * inputs.size
        val hasPeak = tariff.peak != null
        return CostEstimate(
            inputTokens = inputTokens,
            maxOutputTokens = outputTokens,
            inputUsd = inputTokens * rates.input / PER_MILLION,
            maxOutputUsd = outputTokens * rates.output / PER_MILLION,
            isPeak = hasPeak && DeepSeekPeakHours.isPeak(now),
            peakChangesAt = if (hasPeak) DeepSeekPeakHours.nextChange(now) else null,
        )
    }
}
