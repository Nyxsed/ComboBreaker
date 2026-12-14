package ru.nyxsed.combobreaker.core.data.importer.moxfield

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import ru.nyxsed.combobreaker.core.data.error.remoteCall
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.DeckImportSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeck
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldApi
import ru.nyxsed.combobreaker.core.network.spellbook.CommanderSpellbookApi
import ru.nyxsed.combobreaker.core.network.spellbook.SpellbookDeckDto
import ru.nyxsed.combobreaker.core.network.spellbook.SpellbookErrorDto
import java.io.IOException
import java.net.URI
import java.time.Clock
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Import of a public (or unlisted) Moxfield deck by link.
 *
 * 1. Primary: Moxfield deck API v3 (`api2.moxfield.com/v3/decks/all/{id}`) — the whole deck with
 *    name, format, author, all sections and full card/printing data. It is not officially
 *    documented, so its refusals are handled gracefully.
 * 2. Fallback when Moxfield refuses the request (403/429/5xx) or its response format changed:
 *    Commander Spellbook `/card-list-from-url` — only commanders and the main deck, names and
 *    quantities. The user is warned, and on re-import other sections are kept.
 *
 * Private or missing decks (404) are reported as [AppError.DeckNotAvailable] without a fallback.
 */
class MoxfieldDeckImportSource @Inject constructor(
    private val moxfieldApi: MoxfieldApi,
    private val spellbookApi: CommanderSpellbookApi,
    private val json: Json,
    private val clock: Clock,
) : DeckImportSource {

    override val type = DeckSourceType.MOXFIELD
    override val kind = ImportInputKind.LINK

    override fun externalDeckId(input: String): String? = parseDeckId(input)

    override fun canHandle(input: String): Boolean = parseDeckId(input) != null

    override suspend fun import(input: String): AppResult<ImportedDeck> {
        val deckId = parseDeckId(input) ?: return AppResult.Failure(AppError.UnsupportedLink)
        return try {
            AppResult.Success(MoxfieldDeckMapper.map(moxfieldApi.getDeck(deckId), clock.instant()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: AppException) {
            AppResult.Failure(e.error)
        } catch (e: HttpException) {
            when (e.code()) {
                404 -> AppResult.Failure(AppError.DeckNotAvailable)
                403, 429, in 500..599 -> importViaSpellbook(deckId)
                else -> AppResult.Failure(AppError.Remote(e.code()))
            }
        } catch (e: SerializationException) {
            // Moxfield changed its response format: the reduced fallback is better than nothing.
            importViaSpellbook(deckId)
        } catch (e: IOException) {
            AppResult.Failure(AppError.Network)
        }
    }

    private suspend fun importViaSpellbook(deckId: String): AppResult<ImportedDeck> {
        val url = canonicalUrl(deckId)
        return remoteCall {
            val dto = try {
                spellbookApi.cardListFromUrl(url)
            } catch (e: HttpException) {
                throw AppException(e.toSpellbookError(), e)
            }
            dto.toImportedDeck(deckId, url)
        }
    }

    private fun SpellbookDeckDto.toImportedDeck(deckId: String, url: String): ImportedDeck {
        val cards = commanders.map { ImportedDeckCard(it.card.trim(), it.quantity, DeckBoard.COMMANDER) } +
            main.map { ImportedDeckCard(it.card.trim(), it.quantity, DeckBoard.MAIN) }
        if (cards.isEmpty()) throw AppException(AppError.EmptyDeckList)
        return ImportedDeck(
            source = DeckSource(
                type = DeckSourceType.MOXFIELD,
                externalUrl = url,
                externalId = deckId,
                lastSyncedAt = clock.instant(),
            ),
            cards = cards,
            providedBoards = SPELLBOOK_BOARDS,
            // Spellbook gives neither name nor format.
            warnings = listOf(
                ImportWarning.LimitedFallbackUsed,
                ImportWarning.SectionsUnavailable(DeckBoard.entries.toSet() - SPELLBOOK_BOARDS - DeckBoard.COMPANION),
                ImportWarning.CompanionMergedIntoMain,
            ),
        )
    }

    /** Spellbook answers 400 with a `detail` text for all expected failures. */
    private fun HttpException.toSpellbookError(): AppError {
        if (code() != 400) return AppError.Remote(code())
        val detail = runCatching {
            response()?.errorBody()?.string()?.let { json.decodeFromString<SpellbookErrorDto>(it).detail }
        }.getOrNull()
        return when (detail) {
            "Decklist not available" -> AppError.DeckNotAvailable
            "Unsupported website", "Invalid URL" -> AppError.UnsupportedLink
            else -> AppError.Remote(400)
        }
    }

    companion object {
        private val SPELLBOOK_BOARDS = setOf(DeckBoard.COMMANDER, DeckBoard.MAIN)
        private val DECK_PATH = Regex("""^/decks/([\w-]+)(?:/edit)?/?$""")

        fun canonicalUrl(deckId: String) = "https://moxfield.com/decks/$deckId"

        /** `https://www.moxfield.com/decks/AbC-12_x` -> `AbC-12_x`; `null` for other links. */
        fun parseDeckId(input: String): String? {
            val uri = runCatching { URI(input.trim()) }.getOrNull() ?: return null
            if (uri.scheme?.lowercase() !in setOf("http", "https")) return null
            val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
            if (host != "moxfield.com") return null
            return DECK_PATH.matchEntire(uri.path.orEmpty())?.groupValues?.get(1)
        }
    }
}
