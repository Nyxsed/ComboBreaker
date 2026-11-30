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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ContractSchemas
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.DeepSeekProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.llmHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.TokenUsage
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support

/** DeepSeek against a local server, with the answer shapes of its docs; the service is not called. */
class DeepSeekProviderTest {

    private val server = MockWebServer()
    private val key = ApiKey("test-key-123")
    private lateinit var provider: DeepSeekProvider

    @Before
    fun setUp() {
        server.start()
        provider = DeepSeekProvider(llmHttpClient(OkHttpClient()), server.url("/"))
    }

    @After
    fun tearDown() = server.close()

    private fun respond(code: Int, body: String) =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private fun request(outputMode: OutputMode = OutputMode.JSON) = LLMRequest(
        model = "deepseek-flash",
        instructions = "Answer in JSON.",
        content = "The deck.",
        schema = ContractSchemas.PLAN,
        outputMode = outputMode,
        webSearch = false,
        maxOutputTokens = 2048,
    )

    private fun answer(finish: String = "stop", content: String = "{}") =
        """{"model":"deepseek-flash","choices":[{"index":0,"finish_reason":"$finish",
            "message":{"role":"assistant","content":"$content","reasoning_content":"hm"}}],
            "usage":{"prompt_tokens":100,"completion_tokens":40,"total_tokens":140,
            "prompt_cache_hit_tokens":60,"prompt_cache_miss_tokens":40}}"""

    @Test
    fun `a request asks for json and the answer brings its token counts`() = runBlocking {
        respond(200, answer())

        val response = (provider.generate(request(), key) as LLMResult.Success).value

        assertEquals("{}", response.text)
        assertEquals(TokenUsage(inputTokens = 100, outputTokens = 40, cachedInputTokens = 60), response.usage)
        val sent = server.takeRequest()
        assertEquals("/chat/completions", sent.url.encodedPath)
        assertEquals("Bearer test-key-123", sent.headers["Authorization"])
        val body = Json.parseToJsonElement(sent.body!!.utf8()).jsonObject
        assertEquals("deepseek-flash", body["model"]!!.jsonPrimitive.content)
        assertEquals("2048", body["max_tokens"]!!.jsonPrimitive.content)
        assertEquals("json_object", body["response_format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertNull(body["temperature"])
    }

    @Test
    fun `the prompt only mode asks for no format`() {
        assertNull(provider.body(request(OutputMode.TEXT))["response_format"])
    }

    @Test
    fun `models come with their limits and without a schema or a web search`() = runBlocking {
        respond(
            200,
            """{"object":"list","data":[{"id":"deepseek-flash","object":"model","name":"DeepSeek-V4.1-Flash",
                "context_window":1048576,"max_output_tokens":393216}]}""",
        )

        val model = (provider.listModels(key) as LLMResult.Success).value.single()

        assertEquals("/models", server.takeRequest().url.encodedPath)
        assertEquals("DeepSeek-V4.1-Flash", model.name)
        assertEquals(1_048_576, model.contextLength)
        assertEquals(393_216, model.maxOutputTokens)
        assertEquals(Support.NO, model.structuredOutput)
        assertEquals(Support.YES, model.jsonMode)
        assertEquals(Support.NO, model.webSearch)
    }

    @Test
    fun `unfinished and blank answers are errors`() = runBlocking {
        val expected = listOf(
            answer(finish = "length") to LLMError.Truncated,
            answer(finish = "content_filter") to LLMError.Blocked("content_filter"),
            answer(finish = "insufficient_system_resource") to LLMError.Server(503),
            answer(content = "   ") to LLMError.InvalidResponse("The answer has no text"),
        )

        expected.forEach { (body, error) ->
            respond(200, body)
            assertEquals(LLMResult.Failure(error), provider.generate(request(), key))
        }
    }

    @Test
    fun `http errors keep their meaning and never show the key`() = runBlocking {
        respond(401, """{"error":{"message":"Wrong key test-key-123"}}""")
        val unauthorized = (provider.generate(request(), key) as LLMResult.Failure).error as LLMError.Unauthorized
        assertFalse(key.value in unauthorized.detail)

        respond(402, "")
        assertEquals(LLMResult.Failure(LLMError.PaymentRequired("")), provider.checkConnection(key))
        respond(503, "")
        assertEquals(LLMResult.Failure(LLMError.Server(503)), provider.checkConnection(key))
    }
}
