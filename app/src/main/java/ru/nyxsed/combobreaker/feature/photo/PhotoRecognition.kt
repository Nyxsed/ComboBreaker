package ru.nyxsed.combobreaker.feature.photo

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.PrintingRef
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import javax.inject.Inject
import kotlin.math.hypot

/** The text of a picture and the picture's size, in the same units. */
data class PhotoText(val width: Int, val height: Int, val lines: List<TextLine>)

/** Reads the Latin text of a picture on the device. */
interface PhotoTextReader {
    /** `null` when the picture cannot be read. */
    suspend fun read(uri: String): PhotoText?
}

data class RecognizedCard(val name: String, val quantity: Int)

data class RecognizedDeck(
    val cards: List<RecognizedCard>,
    /** What was read on the cards the database does not know; empty when every card was found. */
    val notFound: List<String>,
)

sealed interface PhotoError {
    data object UnreadablePhoto : PhotoError
    data object NoCard : PhotoError
    data class Data(val error: AppError) : PhotoError
}

sealed interface PhotoResult<out T> {
    data class Success<T>(val value: T) : PhotoResult<T>
    data class Failure(val error: PhotoError) : PhotoResult<Nothing>
}

/**
 * Names the cards of a photo without sending it anywhere: the text is read on the device and
 * Scryfall tells which lines are card names. A card whose name was not recognized (another
 * language) is found by the set code and collector number at its bottom.
 */
class RecognizeCardsUseCase @Inject constructor(
    private val reader: PhotoTextReader,
    private val cardData: CardDataSource,
) {
    private class Found(
        val card: ScryfallCard,
        val line: TextLine,
        /** The number written before the name in a deck list; `null` for the title of a card. */
        val listQuantity: Int?,
    )

    /** The Scryfall id of the card closest to the center of the photo. */
    suspend fun centralCard(uri: String): PhotoResult<String> = recognize(uri) { photo, found, _ ->
        found.minBy { hypot(it.line.x - photo.width / 2f, it.line.y - photo.height / 2f) }.card.id
    }

    /**
     * All cards of the photo, in reading order; the same card found several times is one with the
     * sum of them.
     */
    suspend fun deck(uri: String): PhotoResult<RecognizedDeck> = recognize(uri) { _, found, notFound ->
        RecognizedDeck(
            cards = found.groupBy { it.card.name }.map { (name, same) ->
                RecognizedCard(name, same.sumOf { it.listQuantity ?: 1 }.coerceIn(1, 99))
            },
            notFound = notFound,
        )
    }

    private suspend fun <T> recognize(
        uri: String,
        answer: (PhotoText, List<Found>, List<String>) -> T,
    ): PhotoResult<T> {
        val photo = reader.read(uri) ?: return PhotoResult.Failure(PhotoError.UnreadablePhoto)
        val (found, notFound) = try {
            find(photo.lines)
        } catch (e: AppException) {
            return PhotoResult.Failure(PhotoError.Data(e.error))
        }
        return if (found.isEmpty()) {
            PhotoResult.Failure(PhotoError.NoCard)
        } else {
            PhotoResult.Success(answer(photo, found.sortedBy { it.line.y }, notFound))
        }
    }

    /**
     * The name of a card is what is asked first. Only cards whose name was not read are looked up
     * by the set line at the bottom, which is the same in every language.
     */
    private suspend fun find(lines: List<TextLine>): Pair<List<Found>, List<String>> {
        val titles = PhotoTextParser.titles(lines)
        val byName = mutableMapOf<String, ScryfallCard>()
        for (names in titles.flatMap { it.names }.distinct().chunked(CardDataSource.MAX_NAMES)) {
            for (card in cardData.findByNames(names).orThrow().found) {
                byName[CardNames.identityKey(card.name)] = card
                byName[CardNames.identityKey(card.name.substringBefore(" // "))] = card
            }
        }
        val named = titles.mapNotNull { title ->
            title.names.firstNotNullOfOrNull { byName[CardNames.identityKey(it)] }
                ?.let { Found(it, title.line, title.listQuantity) }
        }

        val rest = PhotoTextParser.withoutTitle(PhotoTextParser.printings(lines), named.map { it.line })
        val byPrinting = mutableMapOf<PrintingRef, ScryfallCard>()
        for (refs in rest.map { it.ref }.distinct().chunked(CardDataSource.MAX_NAMES)) {
            byPrinting += cardData.findByPrintings(refs).orThrow().found
        }
        val printed = rest.mapNotNull { printing ->
            byPrinting[printing.ref]?.let { Found(it, printing.line, null) }
        }

        // A card found by its set line counts as read, even though its title was not understood.
        // A single word without a set line is more likely a keyboard key or a diagram than a card.
        val notFound = titles
            .filter { title -> named.none { it.line === title.line } }
            .mapNotNull { title ->
                val printing = PhotoTextParser.printingOf(title.line, rest)
                val name = title.names.firstOrNull() ?: return@mapNotNull null
                when {
                    printing != null && byPrinting[printing.ref] == null -> name
                    printing == null && name.contains(' ') -> name
                    else -> null
                }
            }
            .distinct()
        return named + printed to notFound
    }

    private fun <T> AppResult<T>.orThrow(): T = when (this) {
        is AppResult.Success -> data
        is AppResult.Failure -> throw AppException(error)
    }
}
