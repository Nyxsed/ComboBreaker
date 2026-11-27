package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.domain.combo.ComboDeck
import ru.nyxsed.combobreaker.core.domain.integration.ComboQuery
import ru.nyxsed.combobreaker.core.domain.repository.ComboRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.SavedComboSearch
import javax.inject.Inject

data class DeckCombos(
    /** The deck as it would be searched now. */
    val query: ComboQuery,
    /** Cached result, if any. */
    val saved: SavedComboSearch?,
) {
    val fingerprint: String = ComboDeck.fingerprint(query)

    /** The cached result was found for a different composition of the deck. */
    val isOutdated: Boolean get() = saved != null && saved.deckFingerprint != fingerprint
}

/** The deck's composition together with the cached combo search. Reads local data only. */
class ObserveDeckCombosUseCase @Inject constructor(
    private val deckRepository: DeckRepository,
    private val comboRepository: ComboRepository,
) {
    operator fun invoke(deckId: Long): Flow<DeckCombos> =
        combine(
            deckRepository.observeDeckCards(deckId).map(ComboDeck::query).distinctUntilChanged(),
            comboRepository.observeSearch(deckId),
            ::DeckCombos,
        )
}
