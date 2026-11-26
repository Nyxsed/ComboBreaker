package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.SettingsRepository
import ru.nyxsed.combobreaker.core.model.AppSettings
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.model.Matchup
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange
import ru.nyxsed.combobreaker.core.model.ThemeMode

/** In-memory test doubles of domain repositories. Set [failure] to make the next collection fail. */

class FakeDeckRepository : DeckRepository {
    val summaries = MutableStateFlow<List<DeckSummary>>(emptyList())
    val decks = MutableStateFlow<Map<Long, Deck>>(emptyMap())
    val cards = MutableStateFlow<Map<Long, List<DeckCard>>>(emptyMap())
    var failure: AppError? = null

    override fun observeDeckSummaries(): Flow<List<DeckSummary>> = failingOr(summaries)

    override fun observeDeck(deckId: Long): Flow<Deck?> = failingOr(decks.map { it[deckId] })

    override fun observeDeckCards(deckId: Long): Flow<List<DeckCard>> =
        failingOr(cards.map { it[deckId].orEmpty() })

    private fun <T> failingOr(source: Flow<T>): Flow<T> = flow {
        failure?.let { throw AppException(it) }
        emitAll(source)
    }
}

class FakeMatchupRepository : MatchupRepository {
    val matchups = MutableStateFlow<List<Matchup>>(emptyList())

    override fun observeMatchups(deckId: Long): Flow<List<Matchup>> =
        matchups.map { list -> list.filter { it.deckId == deckId } }

    override fun observeMatchup(matchupId: Long): Flow<Matchup?> =
        matchups.map { list -> list.firstOrNull { it.id == matchupId } }

    override fun observeSideboardChanges(matchupId: Long): Flow<List<MatchupSideboardChange>> =
        MutableStateFlow(emptyList())
}

class FakeSettingsRepository : SettingsRepository {
    private val state = MutableStateFlow(AppSettings())
    var writeFailure: AppError? = null

    override val settings: Flow<AppSettings> = state

    override suspend fun setThemeMode(mode: ThemeMode): AppResult<Unit> =
        write { state.update { it.copy(themeMode = mode) } }

    override suspend fun setUseDynamicColor(enabled: Boolean): AppResult<Unit> =
        write { state.update { it.copy(useDynamicColor = enabled) } }

    private fun write(block: () -> Unit): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        block()
        return AppResult.Success(Unit)
    }
}
