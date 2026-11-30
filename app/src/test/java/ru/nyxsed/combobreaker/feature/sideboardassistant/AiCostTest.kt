package ru.nyxsed.combobreaker.feature.sideboardassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AiCostCalculator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostCurrency
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostDisplay
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeepSeekPeakHours
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ModelTariffs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.TokenUsage
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.formatMoney
import java.time.Instant

class AiCostTest {

    /** 2026-11-30 is a Monday, 2026-12-04 a Friday, 2026-12-05 a Saturday. */
    private fun at(time: String) = Instant.parse(time)

    private val flash = ModelTariffs.of(AIProviderType.DEEPSEEK, LLMModel("deepseek-flash"))!!

    @Test
    fun `peak hours are two windows of working days in utc`() {
        val peak = listOf("01:00:00", "03:59:59", "06:00:00", "09:59:59")
        val regular = listOf("00:59:59", "04:00:00", "05:59:59", "10:00:00", "23:00:00")

        peak.forEach { assertTrue(it, DeepSeekPeakHours.isPeak(at("2026-11-30T${it}Z"))) }
        regular.forEach { assertFalse(it, DeepSeekPeakHours.isPeak(at("2026-11-30T${it}Z"))) }
        assertFalse(DeepSeekPeakHours.isPeak(at("2026-12-05T02:00:00Z")))
        assertFalse(DeepSeekPeakHours.isPeak(at("2026-12-06T07:00:00Z")))
    }

    @Test
    fun `the next change skips the weekend`() {
        assertEquals(at("2026-11-30T04:00:00Z"), DeepSeekPeakHours.nextChange(at("2026-11-30T02:30:00Z")))
        assertEquals(at("2026-11-30T06:00:00Z"), DeepSeekPeakHours.nextChange(at("2026-11-30T04:00:00Z")))
        assertEquals(at("2026-12-07T01:00:00Z"), DeepSeekPeakHours.nextChange(at("2026-12-04T10:00:00Z")))
    }

    @Test
    fun `cached input is cheaper and peak doubles the price`() {
        val usage = TokenUsage(inputTokens = 1_000_000, outputTokens = 1_000_000, cachedInputTokens = 400_000)

        val regular = AiCostCalculator.cost(flash, usage, at("2026-11-30T12:00:00Z"))
        val peak = AiCostCalculator.cost(flash, usage, at("2026-11-30T07:00:00Z"))

        // 0.6 M * 0.15 + 0.4 M * 0.003 + 1 M * 0.6
        assertEquals(0.6912, regular.usd, 1e-9)
        assertFalse(regular.isPeak)
        assertEquals(1.3824, peak.usd, 1e-9)
        assertTrue(peak.isPeak)
    }

    @Test
    fun `an estimate prices the input and the answer limit of every request`() {
        val inputs = listOf("a".repeat(1000), "я".repeat(1000))

        val estimate = AiCostCalculator.estimate(flash, inputs, maxOutputTokens = 10_000, at("2026-11-30T12:00:00Z"))

        assertEquals(900, estimate.inputTokens)
        assertEquals(20_000, estimate.maxOutputTokens)
        assertEquals(900 * 0.15 / 1_000_000, estimate.inputUsd, 1e-12)
        assertEquals(0.012, estimate.maxOutputUsd, 1e-12)
        assertEquals(at("2026-12-01T01:00:00Z"), estimate.peakChangesAt)
    }

    @Test
    fun `only known prices are used`() {
        val listed = LLMModel("v/m", inputPricePerMillion = 1.0, outputPricePerMillion = 2.0)

        assertNull(ModelTariffs.of(AIProviderType.OPENROUTER, listed)!!.peak)
        assertNull(ModelTariffs.of(AIProviderType.DEEPSEEK, LLMModel("deepseek-next")))
        assertNull(ModelTariffs.of(AIProviderType.GEMINI, LLMModel("deepseek-flash")))
        assertEquals(flash, ModelTariffs.of(AIProviderType.DEEPSEEK, LLMModel("deepseek-v4-flash")))
    }

    @Test
    fun `money is shown in roubles only with a rate`() {
        assertEquals("$0.0123", formatMoney(0.0123, CostDisplay()))
        assertEquals("<$0.0001", formatMoney(0.000001, CostDisplay()))
        assertEquals("1.23 ₽", formatMoney(0.0123, CostDisplay(CostCurrency.RUB, 100.0)))
        assertEquals("<0.01 ₽", formatMoney(0.000001, CostDisplay(CostCurrency.RUB, 100.0)))
        assertEquals("$0.0123", formatMoney(0.0123, CostDisplay(CostCurrency.RUB, rubPerUsd = null)))
        assertEquals("$0.003", formatMoney(0.003, CostDisplay(), isPrice = true))
        assertEquals("$0.60", formatMoney(0.6, CostDisplay(), isPrice = true))
    }
}
