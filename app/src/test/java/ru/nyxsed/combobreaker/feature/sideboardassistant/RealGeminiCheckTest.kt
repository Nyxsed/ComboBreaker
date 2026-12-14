package ru.nyxsed.combobreaker.feature.sideboardassistant

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.GeminiProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.llmHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import java.io.File

/**
 * A check against the real Gemini API. It is skipped unless asked for, because it spends the
 * quota of a real key:
 *
 * `COMBOBREAKER_REAL_GEMINI=1`, the key in `apikey.txt` at the project root (ignored by git),
 * optionally `COMBOBREAKER_GEMINI_MODEL`. Sent is the made-up deck of the tests.
 */
class RealGeminiCheckTest {

    private val model = System.getenv("COMBOBREAKER_GEMINI_MODEL") ?: "gemini-3.1-flash-lite"
    private val provider = GeminiProvider(llmHttpClient(OkHttpClient()))
    private val parser = AiResponseParser()
    private val validator = SideboardRecommendationValidator()
    private val prompts = PromptBuilder()

    private fun key(): ApiKey {
        assumeTrue("set COMBOBREAKER_REAL_GEMINI=1 to run", System.getenv("COMBOBREAKER_REAL_GEMINI") == "1")
        val file = File("../apikey.txt")
        assumeTrue("no apikey.txt", file.isFile)
        return ApiKey(file.readText().trim())
    }

    private suspend fun generate(request: LLMRequest, key: ApiKey) = provider.generate(request, key)

    private suspend fun generate(prompt: Prompt, key: ApiKey): LLMResult<LLMResponse> = provider.generate(
        LLMRequest(
            model = model,
            instructions = prompt.instructions,
            content = prompt.content,
            schema = prompt.schema,
            outputMode = OutputMode.JSON_SCHEMA,
            webSearch = false,
            maxOutputTokens = 16_384,
        ),
        key,
    )

    private fun LLMResult<LLMResponse>.text(): String {
        assertTrue("request failed: $this", this is LLMResult.Success)
        return (this as LLMResult.Success).value.text
    }

    @Test
    fun `the key is accepted and the model is listed`() = runBlocking {
        val key = key()

        assertTrue(provider.checkConnection(key) is LLMResult.Success)
        val models = (provider.listModels(key) as LLMResult.Success).value
        println("Real Gemini: ${models.size} generating models")
        assertTrue(models.any { it.id == model })
    }

    @Test
    fun `a real plan follows the contract`() = runBlocking {
        val key = key()
        val request = AssistantFixtures.request(RequestParameters(opponentName = "Mono Blue Faeries"))

        val text = generate(prompts.build(request), key).text()

        val parsed = parser.parsePlan(text)
        assertTrue("not the contract: $parsed", parsed is ParseResult.Success)
        val draft = (parsed as ParseResult.Success).value
        val validation = validator.validate(draft, request)
        // Whether the model picked legal cards is its own matter: the app shows the errors.
        val totals = PlayOrder.entries.joinToString { "$it ${validation.totalIn(it)}/${validation.totalOut(it)}" }
        println("Real Gemini plan: $totals, errors ${validation.errors}, warnings ${validation.warnings}")
    }

    @Test
    fun `a real discovery follows the contract`() = runBlocking {
        val key = key()
        val request = AssistantFixtures.request(RequestParameters(mode = SideboardAssistantMode.MATCHUP_DISCOVERY))

        val text = generate(prompts.build(request), key).text()

        val parsed = parser.parseDiscovery(text)
        assertTrue("not the contract: $parsed", parsed is ParseResult.Success)
        val result = (parsed as ParseResult.Success).value
        println(
            "Real Gemini discovery: ${result.candidates.size} candidates, " +
                "errors ${validator.validate(result, request)}",
        )
    }
}
