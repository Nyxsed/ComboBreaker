package ru.nyxsed.combobreaker.core.data.symbol

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * `GET /symbology` of Scryfall. The fields are those of a real response (also described at
 * https://scryfall.com/docs/api/card-symbols).
 */
@Serializable
data class ScryfallSymbolListDto(val data: List<ScryfallSymbolDto>)

@Serializable
data class ScryfallSymbolDto(
    /** The notation, e.g. `{W/U}`. */
    val symbol: String,
    @SerialName("svg_uri") val svgUri: String? = null,
    val english: String = "",
    val colors: List<String> = emptyList(),
    @SerialName("represents_mana") val representsMana: Boolean = false,
    @SerialName("appears_in_mana_costs") val appearsInManaCosts: Boolean = false,
    @SerialName("mana_value") val manaValue: Double? = null,
)

/** Reads the symbol list and symbol pictures from Scryfall. Every failure gives `null`. */
class ScryfallSymbolProvider(
    private val client: OkHttpClient,
    private val json: Json,
    private val listUrl: HttpUrl = LIST_URL.toHttpUrl(),
    /** Pictures are only taken from the address Scryfall serves them from. */
    private val isPictureAddress: (HttpUrl) -> Boolean = { it.isHttps && it.host == PICTURE_HOST },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    /** The list as received, if it is a symbol list. */
    suspend fun fetchList(): String? =
        get(listUrl, "application/json", MAX_LIST_BYTES)
            ?.decodeToString()
            ?.takeIf { parseList(it) != null }

    fun parseList(content: String): List<ScryfallSymbolDto>? = try {
        json.decodeFromString<ScryfallSymbolListDto>(content).data.ifEmpty { null }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    suspend fun fetchSvg(address: String): ByteArray? {
        val url = address.toHttpUrlOrNull()?.takeIf(isPictureAddress) ?: return null
        return get(url, "image/svg+xml", MAX_SVG_BYTES)?.takeIf { "<svg" in it.decodeToString() }
    }

    private suspend fun get(url: HttpUrl, accept: String, maxBytes: Long): ByteArray? = withContext(dispatcher) {
        try {
            // The API asks for an explicit Accept header; the shared client sets the User-Agent.
            val request = Request.Builder().url(url).header("Accept", accept).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val source = response.body.source()
                // Refuse anything unexpectedly large instead of reading it.
                if (source.request(maxBytes + 1)) null else source.readByteArray()
            }
        } catch (_: IOException) {
            null
        }
    }

    private companion object {
        const val LIST_URL = "https://api.scryfall.com/symbology"
        const val PICTURE_HOST = "svgs.scryfall.io"
        const val MAX_LIST_BYTES = 1L shl 20
        const val MAX_SVG_BYTES = 128L shl 10
    }
}
