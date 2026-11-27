package ru.nyxsed.combobreaker.core.data.symbol

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbol
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbolSource
import java.time.Clock
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/**
 * Extra symbols from the device first, from Scryfall only for what is missing:
 * - nothing is requested until a text actually has a notation the font does not know;
 * - the symbol list is requested once and then once a week at most; an old list serves offline;
 * - a picture is downloaded once;
 * - after a failure the network is left alone for a while, however often the text is shown.
 */
class CachedExtraSymbolSource(
    private val cache: SymbolCache,
    private val provider: ScryfallSymbolProvider,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ExtraSymbolSource {

    /** One request at a time: texts asking for the same symbol share its download. */
    private val mutex = Mutex()
    private val found = ConcurrentHashMap<String, ExtraSymbol>()
    private val retryPictureAt = mutableMapOf<String, Long>()
    private val brokenPictures = mutableSetOf<String>()
    private var retryListAt = Long.MIN_VALUE

    private var list: Map<String, ScryfallSymbolDto>? = null
    private var listStoredAt = Long.MIN_VALUE

    override suspend fun load(key: String): ExtraSymbol? {
        found[key]?.let { if (it.file.isFile) return it }
        return withContext(dispatcher) { mutex.withLock { find(key) } }
    }

    override suspend fun discard(key: String) {
        withContext(dispatcher) {
            mutex.withLock {
                found.remove(key)
                cache.removeSvg(key)
                // Downloading it again right away would most likely bring the same broken picture.
                brokenPictures += key
            }
        }
    }

    private suspend fun find(key: String): ExtraSymbol? {
        if (key in brokenPictures) return null
        cache.svg(key)?.let { file ->
            val description = storedList()?.get(key)?.english.orEmpty()
            return ExtraSymbol(file, description).also { found[key] = it }
        }
        val entry = currentList()?.get(key) ?: return null
        val address = entry.svgUri ?: return null
        val now = clock.millis()
        if (now < (retryPictureAt[key] ?: Long.MIN_VALUE)) return null
        val file = provider.fetchSvg(address)?.let { cache.putSvg(key, it) }
        if (file == null) {
            retryPictureAt[key] = now + RETRY_AFTER.toMillis()
            return null
        }
        return ExtraSymbol(file, entry.english).also { found[key] = it }
    }

    private fun storedList(): Map<String, ScryfallSymbolDto>? {
        if (list == null) {
            cache.list()?.let { stored ->
                list = index(stored.content)
                if (list != null) listStoredAt = stored.storedAtMillis
            }
        }
        return list
    }

    /** The stored list, refreshed when it is old and the network allows. */
    private suspend fun currentList(): Map<String, ScryfallSymbolDto>? {
        val stored = storedList()
        val now = clock.millis()
        val isFresh = stored != null && now - listStoredAt < LIST_LIFETIME.toMillis()
        if (isFresh || now < retryListAt) return stored
        val content = provider.fetchList()
        if (content == null) {
            retryListAt = now + RETRY_AFTER.toMillis()
            return stored
        }
        cache.putList(content)
        list = index(content)
        listStoredAt = now
        return list
    }

    private fun index(content: String): Map<String, ScryfallSymbolDto>? =
        provider.parseList(content)?.associateBy { it.symbol.uppercase() }

    private companion object {
        val LIST_LIFETIME: Duration = Duration.ofDays(7)
        val RETRY_AFTER: Duration = Duration.ofMinutes(10)
    }
}
