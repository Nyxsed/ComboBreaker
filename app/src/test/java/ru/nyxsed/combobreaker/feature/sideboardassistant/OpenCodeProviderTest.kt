package ru.nyxsed.combobreaker.feature.sideboardassistant

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ContractSchemas
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.OpenCodeProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.llmHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.TokenUsage
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support

/**
 * OpenCode against a local server, with the answer shapes of its docs; the service is not called.
 * https://opencode.ai/docs/console/api/inference/ and https://opencode.ai/docs/console/api/models/
 */
class OpenCodeProviderTest {

    private val server = MockWebServer()
    private val key = ApiKey("test-key-123")
    private lateinit var provider: OpenCodeProvider

    @Before
    fun setUp() {
        server.start()
        provider = OpenCodeProvider(llmHttpClient(OkHttpClient()), server.url("/"))
    }

    @After
    fun tearDown() = server.close()

    private fun respond(code: Int, body: String) =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private fun request(outputMode: OutputMode = OutputMode.JSON_SCHEMA) = LLMRequest(
        model = "glm-5.3",
        instructions = "Answer in JSON.",
        content = "The deck.",
        schema = ContractSchemas.PLAN,
        outputMode = outputMode,
        webSearch = false,
        maxOutputTokens = 2048,
    )

    private fun answer(finish: String = "stop", content: String = "{}") =
        """{"model":"glm-5.3","choices":[{"index":0,"finish_reason":"$finish",
            "message":{"role":"assistant","content":"$content"}}],
            "usage":{"prompt_tokens":100,"completion_tokens":40,"cost":0.0001,
            "opencode":{"billing_source":"go","tokens":{"input":40,"output":40,
            "reasoning":0,"cache_read":60}}}}"""

    private val modelList = """{"object":"list","data":[
        {"id":"glm-5.3","object":"model","name":"GLM 5.3","type":"chat",
         "capabilities":{"structured_output":true},
         "limit":{"context":200000,"output":128000},
         "cost":{"text":{"input":{"price":0.56},"output":{"price":1.76}}}},
        {"id":"gpt-image-2.5-sunburst","object":"model","name":"GPT Image","type":"image"},
        {"id":"text-embedding-3-small","object":"model","name":"Embedding","type":"embedding"},
        {"id":"kimi-k3","object":"model","name":"Kimi K3","type":"chat"}]}"""

    @Test
    fun `a request asks for the schema and the answer brings its token counts`() = runBlocking {
        respond(200, answer())

        val response = (provider.generate(request(), key) as LLMResult.Success).value

        assertEquals("{}", response.text)
        assertEquals("glm-5.3", response.model)
        assertEquals(TokenUsage(inputTokens = 100, outputTokens = 40, cachedInputTokens = 60), response.usage)
        val sent = server.takeRequest()
        assertEquals("/openai/v1/chat/completions", sent.url.encodedPath)
        assertEquals("Bearer test-key-123", sent.headers["Authorization"])
        assertTrue(sent.headers["x-opencode-session"]!!.startsWith("ses_"))
        val body = Json.parseToJsonElement(sent.body!!.utf8()).jsonObject
        assertEquals("glm-5.3", body["model"]!!.jsonPrimitive.content)
        assertEquals("2048", body["max_completion_tokens"]!!.jsonPrimitive.content)
        assertEquals("json_schema", body["response_format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(
            "sideboard_assistant_answer",
            body["response_format"]!!.jsonObject["json_schema"]!!.jsonObject["name"]!!.jsonPrimitive.content,
        )
        assertNull(body["temperature"])
    }

    @Test
    fun `the model list keeps chat models with their prices and limits`() = runBlocking {
        respond(200, modelList)

        val models = (provider.listModels(key) as LLMResult.Success).value

        assertEquals(listOf("glm-5.3", "kimi-k3"), models.map { it.id })
        val glm = models.first()
        assertEquals(200_000, glm.contextLength)
        assertEquals(128_000, glm.maxOutputTokens)
        assertEquals(0.56, glm.inputPricePerMillion!!, 0.0001)
        assertEquals(1.76, glm.outputPricePerMillion!!, 0.0001)
        assertEquals(Support.YES, glm.structuredOutput)
        assertEquals(Support.UNKNOWN, models.last().structuredOutput)
        assertEquals(Support.NO, models.last().webSearch)
        assertEquals("/v1/models", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `the list with a stored key checks the connection`() = runBlocking {
        respond(200, modelList)

        assertTrue(provider.checkConnection(key) is LLMResult.Success)
        assertEquals("/v1/models", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `the prompt only mode asks for no format`() {
        assertNull(provider.body(request(OutputMode.TEXT))["response_format"])
    }

    @Test
    fun `a rejected key is unauthorized`() = runBlocking {
        respond(401, """{"error":{"type":"AuthenticationError","message":"Invalid API key"}}""")

        val error = (provider.generate(request(), key) as LLMResult.Failure).error

        assertEquals(LLMError.Unauthorized("Invalid API key"), error)
    }

    @Test
    fun `a key without go is forbidden`() = runBlocking {
        respond(403, """{"type":"error","error":{"type":"EntitlementError",
            "message":"OpenCode Go subscription required."}}""")

        val error = (provider.listModels(key) as LLMResult.Failure).error

        assertEquals(LLMError.Forbidden("OpenCode Go subscription required."), error)
    }

    @Test
    fun `a cut answer is truncated`() = runBlocking {
        respond(200, answer(finish = "length"))

        assertEquals(LLMError.Truncated, (provider.generate(request(), key) as LLMResult.Failure).error)
    }
}
