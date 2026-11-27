package ru.nyxsed.combobreaker.feature.sideboardassistant

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ContractSchemas
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.GeminiProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.OpenRouterProvider
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider.llmHttpClient
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support
import java.util.concurrent.TimeUnit

/**
 * Both providers against a local server. Answers follow the shapes of the official API
 * descriptions (and, for Gemini, of real answers); no real service is called.
 */
class LlmProviderTest {

    private val server = MockWebServer()
    private val key = ApiKey("test-key-123")

    private lateinit var gemini: GeminiProvider
    private lateinit var openRouter: OpenRouterProvider

    @Before
    fun setUp() {
        server.start()
        val client = llmHttpClient(OkHttpClient())
        gemini = GeminiProvider(client, server.url("/"))
        openRouter = OpenRouterProvider(client, server.url("/"))
    }

    @After
    fun tearDown() = server.close()

    private fun respond(code: Int, body: String, headers: Map<String, String> = emptyMap()) {
        val response = MockResponse.Builder().code(code).body(body).addHeader("Content-Type", "application/json")
        headers.forEach { (name, value) -> response.addHeader(name, value) }
        server.enqueue(response.build())
    }

    private fun request(
        outputMode: OutputMode = OutputMode.JSON_SCHEMA,
        webSearch: Boolean = false,
        temperature: Double? = null,
    ) = LLMRequest(
        model = "some-model",
        instructions = "Be brief.",
        content = "The deck.",
        schema = ContractSchemas.PLAN,
        outputMode = outputMode,
        webSearch = webSearch,
        maxOutputTokens = 2048,
        temperature = temperature,
    )

    private fun sentBody(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun <T> errorOf(result: LLMResult<T>): LLMError = (result as LLMResult.Failure).error

    private fun LLMResult<LLMResponse>.value(): LLMResponse = (this as LLMResult.Success).value

    /** All keys and values of a JSON tree. */
    private fun keywords(element: kotlinx.serialization.json.JsonElement): Set<String> = when (element) {
        is JsonObject -> element.keys + element.values.flatMap(::keywords)
        is JsonArray -> element.flatMap(::keywords).toSet()
        else -> emptySet()
    }

    // --- Gemini ---------------------------------------------------------------------------------

    private fun geminiAnswer(finish: String = "STOP", grounding: String = "") = """
        {"candidates":[{"content":{"role":"model","parts":[
            {"text":"thinking","thought":true},{"text":"{\"a\":"},{"text":"1}"}]},
          "finishReason":"$finish"$grounding}],"modelVersion":"some-model-001"}
    """

    @Test
    fun `gemini sends the key in a header and asks for the schema the documented way`() = runBlocking {
        respond(200, geminiAnswer())

        val response = gemini.generate(request(temperature = 0.4), key).value()

        assertEquals("{\"a\":1}", response.text)
        assertEquals("some-model-001", response.model)
        assertFalse(response.searchPerformed)
        val sent = server.takeRequest()
        assertEquals("POST", sent.method)
        assertEquals("/v1beta/models/some-model:generateContent", sent.url.encodedPath)
        assertEquals("test-key-123", sent.headers["x-goog-api-key"])
        assertFalse("test-key-123" in sent.url.toString())
        val body = sentBody(sent.body!!.utf8())
        assertNull(body["tools"])
        val config = body["generationConfig"]!!.jsonObject
        assertEquals("2048", config["maxOutputTokens"]!!.jsonPrimitive.content)
        assertEquals("0.4", config["temperature"]!!.jsonPrimitive.content)
        val format = config["responseFormat"]!!.jsonObject["text"]!!.jsonObject
        assertEquals("APPLICATION_JSON", format["mimeType"]!!.jsonPrimitive.content)
        val keys = keywords(format["schema"]!!)
        assertTrue("gamePlan" in keys)
        assertFalse("minLength" in keys)
        assertFalse("\$schema" in keys)
    }

    @Test
    fun `gemini web search is the google search tool and its pages become the sources`() = runBlocking {
        respond(
            200,
            geminiAnswer(
                grounding = ""","groundingMetadata":{"webSearchQueries":["meta"],"groundingChunks":[
                    {"web":{"uri":"https://example.org/meta","title":"Meta report"}},{"retrievedContext":{}}]}""",
            ),
        )

        val response = gemini.generate(request(OutputMode.TEXT, webSearch = true), key).value()

        assertTrue(response.searchPerformed)
        assertEquals(listOf("https://example.org/meta"), response.citations.map { it.url })
        val body = sentBody(server.takeRequest().body!!.utf8())
        assertEquals("{}", body["tools"]!!.jsonArray.single().jsonObject["googleSearch"].toString())
        assertNull(body["generationConfig"]!!.jsonObject["temperature"])
        assertNull(body["generationConfig"]!!.jsonObject["responseFormat"])
    }

    @Test
    fun `gemini errors are told apart and nothing is sent twice`() = runBlocking {
        val cases = listOf(
            // What the real service answers to a wrong key: 400, not 401.
            Triple(
                400,
                """{"error":{"code":400,"message":"API key not valid.","details":[{"reason":"API_KEY_INVALID"}]}}""",
                LLMError.Unauthorized("API key not valid."),
            ),
            Triple(400, """{"error":{"message":"Bad field."}}""", LLMError.InvalidRequest("Bad field.")),
            Triple(
                400,
                """{"error":{"message":"responseFormat is not supported by this model"}}""",
                LLMError.UnsupportedStructuredOutput("responseFormat is not supported by this model"),
            ),
            Triple(
                400,
                """{"error":{"message":"The input token count exceeds the maximum number of tokens"}}""",
                LLMError.ContextTooLong("The input token count exceeds the maximum number of tokens"),
            ),
            Triple(403, """{"error":{"message":"No access."}}""", LLMError.Forbidden("No access.")),
            Triple(404, """{"error":{"message":"Gone."}}""", LLMError.ModelUnavailable("Gone.")),
            Triple(
                429,
                """{"error":{"message":"Quota.","details":[{"retryDelay":"37s"}]}}""",
                LLMError.RateLimited(37, "Quota."),
            ),
            Triple(500, "oops", LLMError.Server(500)),
            Triple(503, """{"error":{"message":"Busy."}}""", LLMError.Server(503)),
            Triple(504, "", LLMError.Timeout),
        )
        cases.forEach { (code, body, expected) ->
            respond(code, body)
            assertEquals("HTTP $code", expected, errorOf(gemini.generate(request(), key)))
        }
        assertEquals(cases.size, server.requestCount)
    }

    @Test
    fun `gemini answers without a usable result are failures`() = runBlocking {
        respond(200, geminiAnswer(finish = "MAX_TOKENS"))
        respond(200, geminiAnswer(finish = "SAFETY"))
        respond(200, """{"promptFeedback":{"blockReason":"OTHER"}}""")
        respond(200, "{}")
        respond(200, "<html>")

        assertEquals(LLMError.Truncated, errorOf(gemini.generate(request(), key)))
        assertEquals(LLMError.Blocked("SAFETY"), errorOf(gemini.generate(request(), key)))
        assertEquals(LLMError.Blocked("OTHER"), errorOf(gemini.generate(request(), key)))
        assertTrue(errorOf(gemini.generate(request(), key)) is LLMError.InvalidResponse)
        assertTrue(errorOf(gemini.generate(request(), key)) is LLMError.InvalidResponse)
    }

    @Test
    fun `gemini lists the generating models of all pages and claims no capabilities`() = runBlocking {
        respond(
            200,
            """{"models":[{"name":"models/b","displayName":"B","inputTokenLimit":1000,"outputTokenLimit":100,
                "supportedGenerationMethods":["generateContent"]},
                {"name":"models/embed","supportedGenerationMethods":["embedContent"]}],"nextPageToken":"p2"}""",
        )
        respond(200, """{"models":[{"name":"models/a","supportedGenerationMethods":["generateContent"]}]}""")

        val models = (gemini.listModels(key) as LLMResult.Success).value

        assertEquals(listOf("a", "b"), models.map { it.id })
        assertEquals(100, models[1].maxOutputTokens)
        assertTrue(models.all { it.structuredOutput == Support.UNKNOWN && it.webSearch == Support.UNKNOWN })
        server.takeRequest()
        assertEquals("p2", server.takeRequest().url.queryParameter("pageToken"))
    }

    @Test
    fun `a message of a service never carries the key back`() = runBlocking {
        respond(400, """{"error":{"message":"Key test-key-123 has a bad field"}}""")

        val error = errorOf(gemini.generate(request(), key)) as LLMError.InvalidRequest

        assertEquals("Key *** has a bad field", error.detail)
        assertEquals("ApiKey(***)", key.toString())
    }

    // --- OpenRouter -----------------------------------------------------------------------------

    private fun openRouterAnswer(finish: String = "stop", extra: String = "") = """
        {"model":"vendor/some-model","choices":[{"finish_reason":"$finish",
          "message":{"role":"assistant","content":"{\"a\":1}"$extra}}]}
    """

    @Test
    fun `openrouter asks for a strict schema only from endpoints that support it`() = runBlocking {
        respond(200, openRouterAnswer())

        val response = openRouter.generate(request(), key).value()

        assertEquals("vendor/some-model", response.model)
        val sent = server.takeRequest()
        assertEquals("/api/v1/chat/completions", sent.url.encodedPath)
        assertEquals("Bearer test-key-123", sent.headers["Authorization"])
        val body = sentBody(sent.body!!.utf8())
        assertEquals("some-model", body["model"]!!.jsonPrimitive.content)
        assertEquals("2048", body["max_completion_tokens"]!!.jsonPrimitive.content)
        assertNull(body["plugins"])
        assertNull(body["temperature"])
        assertEquals("true", body["provider"]!!.jsonObject["require_parameters"].toString())
        val format = body["response_format"]!!.jsonObject
        assertEquals("json_schema", format["type"]!!.jsonPrimitive.content)
        val schema = format["json_schema"]!!.jsonObject
        assertEquals("true", schema["strict"].toString())
        assertStrict(schema["schema"]!!.jsonObject)
        assertFalse("minLength" in keywords(schema["schema"]!!))
    }

    private fun assertStrict(schema: JsonObject) {
        val properties = schema["properties"] as? JsonObject
        if (properties != null) {
            assertEquals("false", schema["additionalProperties"].toString())
            assertEquals(properties.keys, schema["required"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet())
            properties.values.forEach { assertStrict(it.jsonObject) }
        }
        (schema["items"] as? JsonObject)?.let(::assertStrict)
    }

    @Test
    fun `openrouter json mode, web plugin and cited pages`() = runBlocking {
        respond(
            200,
            openRouterAnswer(
                extra = ""","annotations":[{"type":"url_citation","url_citation":
                    {"url":"https://example.org/a","title":"A","content":"Text","start_index":0,"end_index":1}}]""",
            ),
        )

        val response = openRouter.generate(request(OutputMode.JSON, webSearch = true), key).value()

        assertTrue(response.searchPerformed)
        assertEquals("A", response.citations.single().title)
        val body = sentBody(server.takeRequest().body!!.utf8())
        assertEquals("json_object", body["response_format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("web", body["plugins"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)
        assertNull(body["provider"])
    }

    @Test
    fun `openrouter without citations does not claim a search`() = runBlocking {
        respond(200, openRouterAnswer())

        val response = openRouter.generate(request(OutputMode.TEXT, webSearch = true), key).value()

        assertFalse(response.searchPerformed)
        assertTrue(response.citations.isEmpty())
    }

    @Test
    fun `openrouter errors are told apart`() = runBlocking {
        fun error(message: String) = """{"error":{"code":1,"message":"$message"}}"""
        val cases = listOf(
            Triple(400, error("Bad."), LLMError.InvalidRequest("Bad.")),
            Triple(400, error("response_format is invalid"), LLMError.UnsupportedStructuredOutput("response_format is invalid")),
            Triple(401, error("No auth."), LLMError.Unauthorized("No auth.")),
            Triple(402, error("Credits."), LLMError.PaymentRequired("Credits.")),
            Triple(403, error("Blocked key."), LLMError.Forbidden("Blocked key.")),
            Triple(404, error("No endpoints found."), LLMError.ModelUnavailable("No endpoints found.")),
            Triple(
                404,
                error("No endpoints found that can handle the requested parameters."),
                LLMError.UnsupportedStructuredOutput("No endpoints found that can handle the requested parameters."),
            ),
            Triple(413, error("Large."), LLMError.ContextTooLong("Large.")),
            Triple(502, error("Upstream."), LLMError.Server(502)),
            Triple(524, "", LLMError.Timeout),
            // An error can come inside a successful response.
            Triple(200, """{"error":{"code":429,"message":"Slow down."}}""", LLMError.RateLimited(null, "Slow down.")),
        )
        cases.forEach { (code, body, expected) ->
            respond(code, body)
            assertEquals("HTTP $code $body", expected, errorOf(openRouter.generate(request(), key)))
        }
        respond(429, error("Wait."), mapOf("Retry-After" to "12"))
        assertEquals(LLMError.RateLimited(12, "Wait."), errorOf(openRouter.generate(request(), key)))
        assertEquals(cases.size + 1, server.requestCount)
    }

    @Test
    fun `openrouter cut off, filtered and refused answers are failures`() = runBlocking {
        respond(200, openRouterAnswer(finish = "length"))
        respond(200, openRouterAnswer(finish = "content_filter"))
        respond(200, openRouterAnswer(extra = ",\"refusal\":\"No.\""))
        respond(200, """{"choices":[]}""")

        assertEquals(LLMError.Truncated, errorOf(openRouter.generate(request(), key)))
        assertEquals(LLMError.Blocked("content_filter"), errorOf(openRouter.generate(request(), key)))
        assertEquals(LLMError.Blocked("No."), errorOf(openRouter.generate(request(), key)))
        assertTrue(errorOf(openRouter.generate(request(), key)) is LLMError.InvalidResponse)
    }

    @Test
    fun `openrouter models carry the supported parameters and list prices`() = runBlocking {
        respond(
            200,
            """{"data":[
                {"id":"v/full","name":"Full","context_length":8000,
                 "supported_parameters":["structured_outputs","response_format"],
                 "pricing":{"prompt":"0.000001","completion":"0.000002"}},
                {"id":"v/plain","supported_parameters":[],"pricing":{"prompt":"-1","completion":"-1"}}]}""",
        )

        val (full, plain) = (openRouter.listModels(key) as LLMResult.Success).value

        assertEquals(Support.YES, full.structuredOutput)
        assertEquals(Support.YES, full.jsonMode)
        assertEquals(1.0, full.inputPricePerMillion!!, 1e-9)
        assertEquals(2.0, full.outputPricePerMillion!!, 1e-9)
        assertEquals(Support.NO, plain.structuredOutput)
        assertEquals(Support.NO, plain.jsonMode)
        assertNull(plain.inputPricePerMillion)
        assertEquals("/api/v1/models", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `the connection check generates nothing`() = runBlocking {
        respond(200, """{"data":{}}""")
        respond(401, """{"error":{"message":"No."}}""")
        respond(200, """{"models":[]}""")

        assertEquals(LLMResult.Success(Unit), openRouter.checkConnection(key))
        assertEquals(LLMError.Unauthorized("No."), errorOf(openRouter.checkConnection(key)))
        assertEquals(LLMResult.Success(Unit), gemini.checkConnection(key))

        assertEquals("/api/v1/key", server.takeRequest().url.encodedPath)
        server.takeRequest()
        assertEquals("GET", server.takeRequest().method)
    }

    // --- Transport ------------------------------------------------------------------------------

    @Test
    fun `no network and a timeout are reported as such`() = runBlocking {
        val slow = OpenRouterProvider(
            llmHttpClient(OkHttpClient()).newBuilder().callTimeout(200, TimeUnit.MILLISECONDS).build(),
            server.url("/"),
        )
        server.enqueue(MockResponse.Builder().body("{}").headersDelay(5, TimeUnit.SECONDS).build())
        assertEquals(LLMError.Timeout, errorOf(slow.generate(request(), key)))

        server.close()
        assertEquals(LLMError.NoNetwork, errorOf(gemini.generate(request(), key)))
    }

    @Test
    fun `the client of ai services logs nothing, follows no redirect and never repeats`() = runBlocking {
        val shared = OkHttpClient.Builder().addInterceptor(HttpLoggingInterceptor()).build()
        val client = llmHttpClient(shared)

        assertTrue(client.interceptors.none { it is HttpLoggingInterceptor })
        assertFalse(client.retryOnConnectionFailure)
        assertFalse(client.followRedirects)

        respond(302, "", mapOf("Location" to server.url("/elsewhere").toString()))
        assertTrue(errorOf(gemini.generate(request(), key)) is LLMError.InvalidRequest)
        assertEquals(1, server.requestCount)
    }
}
