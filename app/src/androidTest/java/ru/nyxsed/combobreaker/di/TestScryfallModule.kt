package ru.nyxsed.combobreaker.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import ru.nyxsed.combobreaker.core.data.di.ScryfallModule
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardBatch
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSearchPage
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.PrintingBatch
import ru.nyxsed.combobreaker.core.domain.integration.PrintingRef
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.CardSet
import javax.inject.Singleton

/**
 * UI tests never call Scryfall. By default it knows every card by name and says nothing about
 * it, so the cards of a test keep the data the test gave them; a test can teach it more.
 */
class TestCardDataSource : CardDataSource, CardSetSource {
    /** Cards with data, by name; the others are "found" without any. */
    val known = mutableMapOf<String, ScryfallCard>()
    var searchResults: List<ScryfallCard> = emptyList()
    val rulingsOf = mutableMapOf<String, List<CardRuling>>()

    fun reset() {
        known.clear()
        searchResults = emptyList()
        rulingsOf.clear()
    }

    override suspend fun findByNames(names: List<String>): AppResult<CardBatch> =
        AppResult.Success(
            CardBatch(
                found = names.map { known[it] ?: ScryfallCard("test-$it", it, ImportedCardData(), CardPrinting.Unknown) },
                notFound = emptyList(),
            ),
        )

    override suspend fun findByPrintings(printings: List<PrintingRef>): AppResult<PrintingBatch> =
        AppResult.Success(PrintingBatch(found = emptyMap(), notFound = printings))

    override suspend fun search(query: String, page: Int): AppResult<CardSearchPage> =
        AppResult.Success(CardSearchPage(searchResults, searchResults.size, hasMore = false))

    override suspend fun card(scryfallId: String): AppResult<ScryfallCard> =
        (known.values + searchResults).firstOrNull { it.id == scryfallId }?.let { AppResult.Success(it) }
            ?: AppResult.Failure(AppError.NotFound)

    override suspend fun rulings(scryfallId: String): AppResult<List<CardRuling>> =
        AppResult.Success(rulingsOf[scryfallId].orEmpty())

    override suspend fun setsOf(cardName: String): AppResult<List<CardSet>> =
        AppResult.Success(listOf(CardSet("tst", "Test Set")))
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ScryfallModule::class])
object TestScryfallModule {

    @Provides
    @Singleton
    fun provideTestCardDataSource(): TestCardDataSource = TestCardDataSource()

    @Provides
    @Singleton
    fun provideCardDataSource(source: TestCardDataSource): CardDataSource = source

    @Provides
    fun provideCardSetSource(source: TestCardDataSource): CardSetSource = source
}
