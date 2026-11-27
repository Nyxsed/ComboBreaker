package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboProvider
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboQuery
import ru.nyxsed.combobreaker.core.domain.repository.ComboRepository
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.SavedComboSearch

class FakeComboProvider : ComboProvider {
    override val providerName = "Fake combo database"
    override val websiteUrl = "https://example.org/"

    var result: AppResult<ComboProviderResult> = AppResult.Success(ComboProviderResult(emptyList()))

    /** When set, searches wait for it, so that tests can look at the "searching" state. */
    var gate: CompletableDeferred<Unit>? = null
    val queries = mutableListOf<ComboQuery>()

    override suspend fun findCombos(query: ComboQuery): AppResult<ComboProviderResult> {
        queries += query
        gate?.await()
        return result
    }
}

class FakeComboRepository : ComboRepository {
    val searches = MutableStateFlow<Map<Long, SavedComboSearch>>(emptyMap())
    var writeFailure: AppError? = null

    override fun observeSearch(deckId: Long): Flow<SavedComboSearch?> = searches.map { it[deckId] }

    override suspend fun getSearch(deckId: Long): AppResult<SavedComboSearch?> =
        AppResult.Success(searches.value[deckId])

    override fun observeMatch(deckId: Long, comboId: String): Flow<ComboMatch?> =
        searches.map { all -> all[deckId]?.matches?.firstOrNull { it.combo.id == comboId } }

    override suspend fun saveSearch(deckId: Long, search: SavedComboSearch): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        searches.update { it + (deckId to search) }
        return AppResult.Success(Unit)
    }
}
