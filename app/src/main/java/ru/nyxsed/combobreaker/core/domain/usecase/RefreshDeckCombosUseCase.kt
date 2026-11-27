package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.combo.ComboDeck
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboProvider
import ru.nyxsed.combobreaker.core.domain.integration.IncompleteReason
import ru.nyxsed.combobreaker.core.domain.repository.ComboRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.SavedComboSearch
import java.time.Clock
import javax.inject.Inject

/**
 * Searches combos for the current deck and caches the result.
 *
 * A failed request never touches the cache. A result that is only partly loaded because of an error
 * does not replace a complete cached result of the same deck composition.
 */
class RefreshDeckCombosUseCase @Inject constructor(
    private val deckRepository: DeckRepository,
    private val comboRepository: ComboRepository,
    private val provider: ComboProvider,
    private val clock: Clock,
) {
    /** On success returns why the saved result is incomplete, or `null` if it is complete. */
    suspend operator fun invoke(deckId: Long): AppResult<IncompleteReason?> {
        val query = try {
            ComboDeck.query(deckRepository.observeDeckCards(deckId).first())
        } catch (e: AppException) {
            return AppResult.Failure(e.error)
        }
        if (query.isEmpty) return AppResult.Failure(AppError.EmptyDeckList)

        val result = when (val response = provider.findCombos(query)) {
            is AppResult.Failure -> return response
            is AppResult.Success -> response.data
        }
        val fingerprint = ComboDeck.fingerprint(query)

        val failure = (result.incompleteReason as? IncompleteReason.Failed)?.error
        if (failure != null) {
            val saved = (comboRepository.getSearch(deckId) as? AppResult.Success)?.data
            if (saved != null && saved.isComplete && saved.deckFingerprint == fingerprint) {
                return AppResult.Failure(failure)
            }
        }

        val search = SavedComboSearch(
            providerName = provider.providerName,
            deckFingerprint = fingerprint,
            fetchedAt = clock.instant(),
            matches = result.entries.map { entry ->
                ComboMatch(entry.category, entry.combo, ComboDeck.missingPieces(entry.category, entry.combo, query))
            },
            isComplete = result.incompleteReason == null,
            totalAvailable = result.totalAvailable,
        )
        return when (val stored = comboRepository.saveSearch(deckId, search)) {
            is AppResult.Failure -> stored
            is AppResult.Success -> AppResult.Success(result.incompleteReason)
        }
    }
}
