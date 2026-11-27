package ru.nyxsed.combobreaker.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import ru.nyxsed.combobreaker.core.data.combo.di.ComboProviderModule
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboProvider
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderEntry
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboQuery
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Singleton

/** Test data of UI tests: one complete and one incomplete combo; counts the searches. */
class TestComboProvider : ComboProvider {
    override val providerName = "Commander Spellbook"
    override val websiteUrl = "https://commanderspellbook.com/"

    val searches = AtomicInteger()

    override suspend fun findCombos(query: ComboQuery): AppResult<ComboProviderResult> {
        searches.incrementAndGet()
        fun combo(id: String, vararg cards: String) = Combo(
            id = id,
            cards = cards.map { ComboCard(it) },
            results = listOf("Result of $id"),
            steps = "First step of $id.\nSecond step of $id.",
            url = "https://commanderspellbook.com/combo/$id",
        )
        return AppResult.Success(
            ComboProviderResult(
                listOf(
                    ComboProviderEntry(ComboCategory.INCLUDED, combo("full", "Test Oracle", "Test Pact")),
                    ComboProviderEntry(ComboCategory.ALMOST_INCLUDED, combo("short", "Test Oracle", "Absent Card")),
                ),
                totalAvailable = 2,
            ),
        )
    }
}

/** UI tests never call Commander Spellbook. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ComboProviderModule::class])
object TestComboProviderModule {

    @Provides
    @Singleton
    fun provideTestComboProvider(): TestComboProvider = TestComboProvider()

    @Provides
    fun provideComboProvider(provider: TestComboProvider): ComboProvider = provider
}
