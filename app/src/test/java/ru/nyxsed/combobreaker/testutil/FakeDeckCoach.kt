package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SavedDeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardCatalog
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.DeckCoachRepository

class FakeDeckCoachRepository : DeckCoachRepository {
    val reports = MutableStateFlow<List<SavedDeckCoachReport>>(emptyList())
    var writeFailure: AppError? = null

    override fun observeReports(deckId: Long): Flow<List<SavedDeckCoachReport>> =
        reports.map { all -> all.filter { it.report.deckId == deckId }.sortedByDescending { it.id } }

    override suspend fun save(report: DeckCoachReport): AppResult<Long> {
        writeFailure?.let { return AppResult.Failure(it) }
        val id = reports.value.size + 1L
        reports.update { it + SavedDeckCoachReport(id, report) }
        return AppResult.Success(id)
    }

    override suspend fun delete(id: Long): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        reports.update { all -> all.filterNot { it.id == id } }
        return AppResult.Success(Unit)
    }
}

/** A card database that knows only [cards]; unknown names are not found. */
class FakeCardCatalog(vararg found: CardLookup.Found) : CardCatalog {
    private val cards = found.associateBy { it.name.lowercase() }
    val requests = mutableListOf<String>()
    var isUnavailable = false

    override suspend fun find(name: String): CardLookup {
        requests += name
        if (isUnavailable) return CardLookup.Unavailable
        return cards[name.lowercase()] ?: CardLookup.NotFound
    }
}
