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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ContractSchemas
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.DeepSeekProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.llmHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.TokenUsage
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTargetRules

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

    private companion object {
        const val PRO_RESULT = """{"type":"web_search_result","title":"News","url":"https://example.com/news",
            "encrypted_content":"x","page_age":"May 1, 2026","snippet":"The meta.","site_name":null}"""
    }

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

    /** An answer of the web tools, as the "Chat Completions API" part of their guide shows it. */
    private fun searchAnswer(annotations: String = "", status: String = "completed") =
        """{"model":"deepseek-flash","choices":[{"index":0,"finish_reason":"stop","message":{
            "role":"assistant","content":"Found it.\n```json\n{}\n```",$annotations
            "server_tool_calls":[{"index":0,"reasoning_content":"","calls":[
                {"index":0,"id":"srvtoolu_s_00_1","type":"deepseek_web_search","kind":"deep_search",
                 "action":{"type":"search","queries":["modern metagame"]},"status":"$status",
                 "sources":[
                    {"type":"url","url":"https://example.com/news","title":"News","snippet":"The meta.",
                     "site_name":"Example","site_icon":null,"published_at":"2026-01-02T03:04:05+00:00"},
                    {"type":"url","url":"https://example.com/other","title":"","published_at":null}]},
                {"index":1,"id":"srvtoolu_ds_00_2","type":"deepseek_web_search","kind":"deep_search",
                 "action":{"type":"open_page","url":"https://example.com/page"},"status":"$status",
                 "page":{"url":"https://example.com/page","title":"Page","published_at":null}}]}]}}],
            "usage":{"prompt_tokens":1905,"completion_tokens":72,"total_tokens":1977,
            "server_tool_use":{"tool_search":1,"tool_fetch":1,"tool_image_search":0}}}"""

    private suspend fun searched(body: String): LLMResponse {
        respond(200, body)
        return (provider.generate(request().copy(webSearch = true), key) as LLMResult.Success).value
    }

    @Test
    fun `a web search declares the tool and drops the json mode`() = runBlocking {
        searched(searchAnswer())

        val body = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("""[{"type":"deepseek_web_search"}]""", body["tools"].toString())
        assertNull(body["response_format"])
        assertNull(body["thinking"])
        assertNull(body["web_search_options"])
        assertNull(provider.body(request())["tools"])
    }

    @Test
    fun `the pages the answer cites are its sources`() = runBlocking {
        val response = searched(
            searchAnswer(
                annotations = """"annotations":[{"type":"url_citation","url_citation":
                    {"url":"https://example.com/news","title":"https://example.com/news",
                     "start_index":0,"end_index":5}}],""",
            ),
        )

        assertTrue(response.searchPerformed)
        assertEquals(
            listOf(ResearchSource("News", "https://example.com/news", "2026-01-02", description = "The meta.")),
            response.citations,
        )
        assertEquals(TokenUsage(inputTokens = 1905, outputTokens = 72), response.usage)
    }

    @Test
    fun `without citations the opened and the found pages are the sources`() = runBlocking {
        val response = searched(searchAnswer())

        assertTrue(response.searchPerformed)
        assertEquals(
            listOf("https://example.com/page", "https://example.com/news", "https://example.com/other"),
            response.citations.map { it.url },
        )
        assertEquals("https://example.com/other", response.citations.last().title)
    }

    @Test
    fun `a failed or unreported search is not a search`() = runBlocking {
        listOf(searchAnswer(status = "failed"), answer(content = "See https://example.com/said")).forEach {
            val response = searched(it)

            assertFalse(response.searchPerformed)
            assertEquals(emptyList<ResearchSource>(), response.citations)
        }
    }

    @Test
    fun `a generation that fails after http 200 shows the message of the service`() = runBlocking {
        respond(200, """{"error":{"message":"The model failed."},"usage":{}}""")

        assertEquals(
            LLMResult.Failure(LLMError.InvalidResponse("The model failed.")),
            provider.generate(request().copy(webSearch = true), key),
        )
    }

    private fun proRequest() = request().copy(model = "deepseek-v4-pro", webSearch = true)

    /** A message with the blocks of the `web_search` tool, as the API reference describes them. */
    private fun message(citations: String = "", result: String = PRO_RESULT, stop: String = "end_turn") =
        """{"id":"1","type":"message","role":"assistant","model":"deepseek-v4-pro","content":[
            {"type":"thinking","thinking":"hm {}","signature":"s"},
            {"type":"server_tool_use","id":"srvtoolu_1","name":"web_search","input":{"query":"meta"},
             "caller":{"type":"direct"}},
            {"type":"web_search_tool_result","tool_use_id":"srvtoolu_1","content":[$result]},
            {"type":"text","text":"{\"a\":"$citations},{"type":"text","text":"1}"}],
            "stop_reason":"$stop","stop_sequence":null,
            "usage":{"input_tokens":2912,"cache_creation_input_tokens":0,"cache_read_input_tokens":256,
            "output_tokens":52,"service_tier":"standard",
            "server_tool_use":{"web_search_requests":1,"tool_search":1}}}"""

    private suspend fun proAnswer(body: String): LLMResult<LLMResponse> {
        respond(200, body)
        return provider.generate(proRequest(), key)
    }

    @Test
    fun `pro searches through the messages api`() = runBlocking {
        val response = (proAnswer(message()) as LLMResult.Success).value

        val sent = server.takeRequest()
        assertEquals("/anthropic/v1/messages", sent.url.encodedPath)
        assertEquals("Bearer test-key-123", sent.headers["Authorization"])
        val body = Json.parseToJsonElement(sent.body!!.utf8()).jsonObject
        assertEquals("""[{"type":"web_search_20250305","name":"web_search"}]""", body["tools"].toString())
        assertEquals("Answer in JSON.", body["system"]!!.jsonPrimitive.content)
        assertEquals("""[{"role":"user","content":"The deck."}]""", body["messages"].toString())
        assertEquals("2048", body["max_tokens"]!!.jsonPrimitive.content)
        assertNull(body["response_format"])
        assertNull(body["thinking"])

        assertEquals("""{"a":1}""", response.text)
        // The cached tokens are not part of `input_tokens` in this format.
        assertEquals(TokenUsage(inputTokens = 3168, outputTokens = 52, cachedInputTokens = 256), response.usage)
        assertTrue(response.searchPerformed)
        assertEquals(
            listOf(ResearchSource("News", "https://example.com/news", "May 1, 2026", description = "The meta.")),
            response.citations,
        )
    }

    @Test
    fun `the citations of a message are its sources`() = runBlocking {
        val citations = ""","citations":[{"type":"web_search_result_location","url":"https://example.com/cited",
            "title":null,"encrypted_index":"","cited_text":"The answer."}]"""

        val response = (proAnswer(message(citations)) as LLMResult.Success).value

        assertEquals(
            listOf(ResearchSource("https://example.com/cited", "https://example.com/cited")),
            response.citations,
        )
    }

    @Test
    fun `a failed search of a message is not a search`() = runBlocking {
        val failed = """{"type":"web_search_tool_result_error","error_code":"unavailable"}"""

        val response = (proAnswer(message(result = failed)) as LLMResult.Success).value

        assertFalse(response.searchPerformed)
        assertEquals(emptyList<ResearchSource>(), response.citations)
    }

    @Test
    fun `unfinished messages are errors`() = runBlocking {
        assertEquals(LLMResult.Failure(LLMError.Truncated), proAnswer(message(stop = "max_tokens")))
        assertEquals(LLMResult.Failure(LLMError.Blocked("refusal")), proAnswer(message(stop = "refusal")))
        assertEquals(
            LLMResult.Failure(LLMError.InvalidResponse("The model failed.")),
            proAnswer("""{"type":"error","error":{"type":"api_error","message":"The model failed."}}"""),
        )
    }

    @Test
    fun `pro without a search stays on chat completions`() = runBlocking {
        respond(200, answer())

        provider.generate(proRequest().copy(webSearch = false), key)

        assertEquals("/chat/completions", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `only the documented models search the web, also when stored earlier`() {
        assertEquals(Support.YES, provider.unlistedModel("deepseek-flash").webSearch)
        assertEquals(Support.YES, provider.unlistedModel("deepseek-v4-pro").webSearch)
        assertEquals(Support.UNKNOWN, provider.unlistedModel("deepseek-next").webSearch)

        // Settings saved while the app had no search for DeepSeek.
        val settings = AIProviderSettings(
            isApiAllowed = true,
            provider = AIProviderType.DEEPSEEK,
            models = mapOf(AIProviderType.DEEPSEEK to LLMModel("deepseek-flash", webSearch = Support.NO)),
            isWebSearchAllowed = true,
        )
        assertTrue(ApiTargetRules.target(settings, setOf(AIProviderType.DEEPSEEK)).canSearchWeb)
    }

    @Test
    fun `models come with their limits, without a schema and with a web search`() = runBlocking {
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
        assertEquals(Support.YES, model.webSearch)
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
