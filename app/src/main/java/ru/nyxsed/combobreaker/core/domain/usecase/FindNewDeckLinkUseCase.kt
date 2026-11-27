package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.integration.DeckImportSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import javax.inject.Inject

/**
 * Looks in a text, e.g. from the clipboard, for a link to a deck that can be imported and that
 * the library does not have yet. A deck is the same when its service and its id there are the
 * same, however the link is written. Nothing is requested from the network.
 */
class FindNewDeckLinkUseCase @Inject constructor(
    private val sources: Set<@JvmSuppressWildcards DeckImportSource>,
    private val decks: DeckRepository,
) {
    /** @return the link to import, or `null` if there is none or its deck is already saved. */
    suspend operator fun invoke(text: String?): String? {
        val words = text?.split(WHITESPACE)?.filter { it.isNotEmpty() }.orEmpty()
        val linkSources = sources.filter { it.kind == ImportInputKind.LINK }
        val (link, source, deckId) = words.firstNotNullOfOrNull { word ->
            linkSources.firstNotNullOfOrNull { source ->
                source.externalDeckId(word)?.let { Triple(word, source, it) }
            }
        } ?: return null
        val saved = try {
            decks.observeDeckSummaries().first()
        } catch (_: AppException) {
            // Without the library it cannot be told whether the deck is new: do not import.
            return null
        }
        val isSaved = saved.any { it.deck.source.type == source.type && it.deck.source.externalId == deckId }
        return link.takeUnless { isSaved }
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
    }
}
