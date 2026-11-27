package ru.nyxsed.combobreaker.core.data.combo

import retrofit2.HttpException
import ru.nyxsed.combobreaker.core.data.error.toRemoteAppError
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboProvider
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderEntry
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboQuery
import ru.nyxsed.combobreaker.core.domain.integration.ComboQueryCard
import ru.nyxsed.combobreaker.core.domain.integration.IncompleteReason
import ru.nyxsed.combobreaker.core.network.spellbook.CommanderSpellbookApi
import ru.nyxsed.combobreaker.core.network.spellbook.SpellbookCardRequestDto
import ru.nyxsed.combobreaker.core.network.spellbook.SpellbookCombosPageDto
import ru.nyxsed.combobreaker.core.network.spellbook.SpellbookDeckRequestDto
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * [ComboProvider] backed by Commander Spellbook's `POST /find-my-combos`.
 *
 * - All pages are loaded (the server orders results by popularity across categories, so every
 *   category may continue on later pages), up to [maxPages] to keep the number of calls small.
 *   Requests are spaced out by the HTTP client.
 * - If a later page fails, the pages already loaded are returned as an incomplete result.
 * - After HTTP 429 no request is sent until the time given by `Retry-After` (a minute by default).
 */
@Singleton
class CommanderSpellbookProvider(
    private val api: CommanderSpellbookApi,
    private val clock: Clock,
    private val pageSize: Int,
    private val maxPages: Int,
) : ComboProvider {

    @Inject
    constructor(api: CommanderSpellbookApi, clock: Clock) : this(api, clock, PAGE_SIZE, MAX_PAGES)

    override val providerName = "Commander Spellbook"
    override val websiteUrl = CommanderSpellbookApi.WEBSITE_URL

    @Volatile
    private var blockedUntil: Instant = Instant.MIN

    override suspend fun findCombos(query: ComboQuery): AppResult<ComboProviderResult> {
        if (query.commanders.size > MAX_COMMANDER_ENTRIES || query.main.size > MAX_MAIN_ENTRIES) {
            return AppResult.Failure(AppError.DeckTooLarge)
        }
        val request = SpellbookDeckRequestDto(
            main = query.main.map { it.toDto() },
            commanders = query.commanders.map { it.toDto() },
        )

        // Keyed by combo id: if the database changes between two pages, a combo may repeat.
        val entries = LinkedHashMap<String, ComboProviderEntry>()
        var total: Int? = null
        var incomplete: IncompleteReason? = null
        var page = 0
        while (true) {
            val response = when (val result = loadPage(request, page)) {
                is AppResult.Success -> result.data
                is AppResult.Failure -> {
                    if (page == 0) return result
                    incomplete = IncompleteReason.Failed(result.error)
                    break
                }
            }
            if (page == 0) total = response.count
            SpellbookComboMapper.entries(response.results).forEach { entries.putIfAbsent(it.combo.id, it) }
            page++
            if (response.next == null) break
            if (page >= maxPages) {
                incomplete = IncompleteReason.TooManyResults
                break
            }
        }
        return AppResult.Success(ComboProviderResult(entries.values.toList(), total, incomplete))
    }

    private suspend fun loadPage(request: SpellbookDeckRequestDto, page: Int): AppResult<SpellbookCombosPageDto> {
        val wait = Duration.between(clock.instant(), blockedUntil)
        if (!wait.isNegative && !wait.isZero) return AppResult.Failure(AppError.RateLimited(wait.roundedUpSeconds()))

        return try {
            AppResult.Success(
                api.findMyCombos(request, limit = pageSize, offset = page * pageSize, count = page == 0),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == HTTP_TOO_MANY_REQUESTS) {
                val seconds = e.response()?.headers()?.get("Retry-After")?.toLongOrNull()
                    ?.coerceIn(1, MAX_BACKOFF_SECONDS) ?: DEFAULT_BACKOFF_SECONDS
                blockedUntil = clock.instant().plusSeconds(seconds)
                AppResult.Failure(AppError.RateLimited(seconds))
            } else {
                AppResult.Failure(e.toRemoteAppError())
            }
        } catch (e: Exception) {
            AppResult.Failure(e.toRemoteAppError())
        }
    }

    private fun ComboQueryCard.toDto() = SpellbookCardRequestDto(card = name, quantity = quantity)

    private fun Duration.roundedUpSeconds(): Long = (toMillis() + 999) / 1000

    companion object {
        /** The server's maximum. */
        const val PAGE_SIZE = 1000

        /** Up to 6000 combos; about six calls for one user action at most. */
        const val MAX_PAGES = 6

        /** Limits of the `DeckRequest` schema. */
        private const val MAX_MAIN_ENTRIES = 600
        private const val MAX_COMMANDER_ENTRIES = 12

        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val DEFAULT_BACKOFF_SECONDS = 60L
        private const val MAX_BACKOFF_SECONDS = 3600L
    }
}
