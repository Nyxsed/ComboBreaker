package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.repository.CardRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** Which cards of a deck are asked about, and what is asked. */
enum class CardRefreshScope {
    /** Cards Scryfall has not described yet: data and legality. Right after an import. */
    MISSING_DATA,

    /** Every card: data, legality and rulings. The user asked for an update. */
    EVERYTHING,
}

data class CardRefreshProgress(val done: Int, val total: Int)

data class CardRefreshOutcome(
    /** Cards Scryfall gave data for. */
    val updated: Int,
    /** Cards Scryfall does not know by their names. */
    val notFound: List<String>,
    /** Cards whose rulings could not be loaded, although Scryfall answered about the rest. */
    val rulingsFailed: Int = 0,
)

/**
 * Asks the card database about the cards of a deck and stores what it says: the data of the card
 * (cost, type, text, colors) and its legality in every format, and with [CardRefreshScope.EVERYTHING]
 * the rulings. What is received is saved batch by batch, so an interrupted update keeps its progress.
 *
 * Tokens are skipped: their names are not unique, so a lookup by name could pick the wrong card.
 */
class RefreshCardDataUseCase @Inject constructor(
    private val deckRepository: DeckRepository,
    private val cardRepository: CardRepository,
    private val cardDataSource: CardDataSource,
) {

    suspend operator fun invoke(
        deckId: Long,
        scope: CardRefreshScope,
        onProgress: (CardRefreshProgress) -> Unit = {},
    ): AppResult<CardRefreshOutcome> {
        val deckCards = try {
            deckRepository.observeDeckCards(deckId).first()
        } catch (e: AppException) {
            return AppResult.Failure(e.error)
        }
        val cards = deckCards
            .filter { it.board != DeckBoard.TOKENS }
            .map { it.card }
            .distinctBy { it.id }
            .filter { scope == CardRefreshScope.EVERYTHING || it.scryfallSyncedAt == null }
        return refresh(cards, scope, onProgress)
    }

    /** Every card the library's decks use (not their tokens): data, legality and rulings. */
    suspend fun refreshLibrary(onProgress: (CardRefreshProgress) -> Unit = {}): AppResult<CardRefreshOutcome> {
        val cards = when (val result = cardRepository.getCardsInDecks()) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }
        return refresh(cards, CardRefreshScope.EVERYTHING, onProgress)
    }

    /** One card: data, legality and rulings. */
    suspend fun refreshCard(card: Card): AppResult<CardRefreshOutcome> =
        refresh(listOf(card), CardRefreshScope.EVERYTHING, {})

    /**
     * Cards the library's decks use whose data is missing or older than [ttl] as of [now].
     * Rulings are not loaded in the background: only the data and legality are refreshed.
     * Tokens are skipped by [getCardsInDecks].
     */
    suspend fun refreshStaleLibrary(
        now: Instant,
        ttl: Duration,
        onProgress: (CardRefreshProgress) -> Unit = {},
    ): AppResult<CardRefreshOutcome> {
        val cards = when (val result = cardRepository.getCardsInDecks()) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }
        val cutoff = now.minus(ttl)
        val stale = cards.filter { card ->
            val syncedAt = card.scryfallSyncedAt
            syncedAt == null || syncedAt.isBefore(cutoff)
        }
        return refresh(stale, CardRefreshScope.MISSING_DATA, onProgress)
    }

    private suspend fun refresh(
        cards: List<Card>,
        scope: CardRefreshScope,
        onProgress: (CardRefreshProgress) -> Unit,
    ): AppResult<CardRefreshOutcome> {
        if (cards.isEmpty()) return AppResult.Success(CardRefreshOutcome(updated = 0, notFound = emptyList()))

        val steps = cards.size * (if (scope == CardRefreshScope.EVERYTHING) 2 else 1)
        var done = 0
        onProgress(CardRefreshProgress(done, steps))

        val notFound = mutableListOf<String>()
        // What rulings are loaded with: the Scryfall id of one printing of each found card.
        val rulingTargets = mutableListOf<Pair<Long, String>>()
        var updated = 0

        for (batch in cards.chunked(CardDataSource.MAX_NAMES)) {
            val answer = when (val result = cardDataSource.findByNames(batch.map { it.name })) {
                is AppResult.Failure -> return result
                is AppResult.Success -> result.data
            }
            val foundByKey = answer.found.associateBy { CardNames.identityKey(it.name) }
            val toSave = mutableMapOf<Long, ImportedCardData>()
            for (card in batch) {
                val found = foundByKey[CardNames.identityKey(card.name)]
                if (found == null) {
                    notFound += card.name
                } else {
                    toSave[card.id] = found.data
                    rulingTargets += card.id to found.id
                }
            }
            (cardRepository.saveCardData(toSave) as? AppResult.Failure)?.let { return it }
            updated += toSave.size
            done += batch.size
            onProgress(CardRefreshProgress(done, steps))
        }

        var rulingsFailed = 0
        if (scope == CardRefreshScope.EVERYTHING) {
            // Cards the database does not know have no rulings to load either.
            done += notFound.size
            for ((cardId, scryfallId) in rulingTargets) {
                when (val result = cardDataSource.rulings(scryfallId)) {
                    is AppResult.Success -> (cardRepository.saveRulings(cardId, result.data) as? AppResult.Failure)?.let { return it }
                    is AppResult.Failure -> {
                        // No connection or a limit stops everything; a refused single card does not.
                        if (result.error.stopsTheUpdate) return result
                        rulingsFailed++
                    }
                }
                done++
                onProgress(CardRefreshProgress(done, steps))
            }
        }
        return AppResult.Success(CardRefreshOutcome(updated, notFound, rulingsFailed))
    }

    private val AppError.stopsTheUpdate: Boolean
        get() = this == AppError.Network || this == AppError.Timeout || this is AppError.RateLimited
}
