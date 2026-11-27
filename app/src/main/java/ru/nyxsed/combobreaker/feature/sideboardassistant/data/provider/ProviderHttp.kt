package ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** An HTTP answer as far as the providers need it. */
data class HttpAnswer(
    val code: Int,
    val body: String,
    val retryAfterSeconds: Long?,
)

sealed interface HttpOutcome {
    data class Answered(val answer: HttpAnswer) : HttpOutcome
    data class Failed(val error: LLMError) : HttpOutcome
}

/** The client of AI services, made from the app's shared one. */
fun llmHttpClient(shared: OkHttpClient): OkHttpClient = shared.newBuilder()
    // Requests carry a key and the user's texts: they are never logged.
    .apply { interceptors().removeAll { it is HttpLoggingInterceptor } }
    // A generation may cost money, so it is never sent again on its own.
    .retryOnConnectionFailure(false)
    // The key is for one host only and must not follow a redirect elsewhere.
    .followRedirects(false)
    .followSslRedirects(false)
    // Reasoning models may take minutes.
    .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .build()

private const val READ_TIMEOUT_SECONDS = 240L
private const val CALL_TIMEOUT_SECONDS = 270L

/** Sends [request]; cancelling the coroutine cancels the call. */
suspend fun OkHttpClient.answer(request: Request): HttpOutcome = try {
    suspendCancellableCoroutine { continuation ->
        val call = newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use {
                            continuation.resume(
                                HttpOutcome.Answered(
                                    HttpAnswer(
                                        code = it.code,
                                        body = it.body.string(),
                                        retryAfterSeconds = it.header("Retry-After")?.toLongOrNull(),
                                    ),
                                ),
                            )
                        }
                    } catch (e: IOException) {
                        continuation.resumeWithException(e)
                    }
                }
            },
        )
    }
} catch (_: InterruptedIOException) {
    // Socket and whole-call timeouts.
    HttpOutcome.Failed(LLMError.Timeout)
} catch (_: IOException) {
    HttpOutcome.Failed(LLMError.NoNetwork)
}

internal fun Json.parseObject(text: String): JsonObject? = try {
    parseToJsonElement(text) as? JsonObject
} catch (_: SerializationException) {
    null
}

internal fun JsonElement?.child(name: String): JsonElement? = (this as? JsonObject)?.get(name)

internal fun JsonElement?.items(): List<JsonElement> = (this as? JsonArray).orEmpty()

internal fun JsonElement?.string(): String? = (this as? JsonPrimitive)?.contentOrNull

/** A message of a service for the user: short, and never with the key even if it was echoed. */
internal fun safeDetail(message: String?, key: ApiKey): String {
    val text = message.orEmpty()
    val withoutKey = if (key.value.isEmpty()) text else text.replace(key.value, "***")
    return withoutKey.lineSequence().joinToString(" ").trim().take(MAX_DETAIL)
}

private const val MAX_DETAIL = 300

/** A message that says the request was too long for the model. A heuristic over the wording. */
internal fun isAboutContextLength(message: String): Boolean {
    val text = message.lowercase()
    return ("token" in text || "context" in text) &&
        listOf("exceed", "too long", "maximum context", "too large").any { it in text }
}

/** A message that rejects the asked answer format. A heuristic over the wording. */
internal fun isAboutStructuredOutput(message: String): Boolean {
    val text = message.lowercase()
    return listOf(
        "response_format", "responseformat", "response format", "response schema", "response_schema",
        "responseschema", "json schema", "json_schema", "structured output", "structured_output",
        "response mime type", "response_mime_type", "json mode",
    ).any { it in text }
}
