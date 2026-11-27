package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderEntry
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderResult
import ru.nyxsed.combobreaker.core.domain.integration.IncompleteReason
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.MissingCard
import ru.nyxsed.combobreaker.testutil.FakeComboProvider
import ru.nyxsed.combobreaker.testutil.FakeComboRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.TestData

class RefreshDeckCombosUseCaseTest {

    private val decks = FakeDeckRepository()
    private val combos = FakeComboRepository()
    private val provider = FakeComboProvider()
    private val refresh = RefreshDeckCombosUseCase(decks, combos, provider, TestData.CLOCK)
    private val observe = ObserveDeckCombosUseCase(decks, combos)

    private fun setDeck(vararg names: String) {
        decks.cards.value = mapOf(
            1L to names.mapIndexed { i, name -> TestData.deckCard(i.toLong(), name, 1, DeckBoard.MAIN) },
        )
    }

    private fun entry(id: String, category: ComboCategory, vararg cards: String) =
        ComboProviderEntry(category, Combo(id = id, cards = cards.map { ComboCard(it) }, url = ""))

    private fun succeed(vararg entries: ComboProviderEntry, reason: IncompleteReason? = null) {
        provider.result = AppResult.Success(
            ComboProviderResult(entries.toList(), totalAvailable = entries.size, incompleteReason = reason),
        )
    }

    @Test
    fun `searches the real deck, works out missing cards and caches the result`() = runTest {
        setDeck("A", "B")
        succeed(
            entry("full", ComboCategory.INCLUDED, "A", "B"),
            entry("almost", ComboCategory.ALMOST_INCLUDED, "A", "C"),
        )

        assertEquals(AppResult.Success(null), refresh(1))

        assertEquals(listOf("A", "B"), provider.queries.single().main.map { it.name })
        val saved = combos.searches.value.getValue(1)
        assertTrue(saved.isComplete)
        assertEquals(TestData.NOW, saved.fetchedAt)
        assertEquals("Fake combo database", saved.providerName)
        assertTrue(saved.matches.first().missing.isEmpty)
        assertEquals(listOf(MissingCard("C", 1)), saved.matches.last().missing.cards)
    }

    @Test
    fun `cached result becomes outdated only when the searched cards change`() = runTest {
        setDeck("A")
        succeed()
        refresh(1)
        assertFalse(observe(1).first().isOutdated)

        decks.cards.value = mapOf(1L to decks.cards.value.getValue(1) + TestData.deckCard(9, "Side", 2, DeckBoard.SIDEBOARD))
        assertFalse(observe(1).first().isOutdated)

        setDeck("A", "New card")
        assertTrue(observe(1).first().isOutdated)

        refresh(1)
        assertFalse(observe(1).first().isOutdated)
    }

    @Test
    fun `failed request leaves the cache untouched`() = runTest {
        setDeck("A")
        succeed(entry("x", ComboCategory.INCLUDED, "A"))
        refresh(1)
        val cached = combos.searches.value.getValue(1)

        provider.result = AppResult.Failure(AppError.Network)

        assertEquals(AppResult.Failure(AppError.Network), refresh(1))
        assertEquals(cached, combos.searches.value.getValue(1))
    }

    @Test
    fun `partial result is saved and reported as incomplete`() = runTest {
        setDeck("A")
        succeed(entry("x", ComboCategory.INCLUDED, "A"), reason = IncompleteReason.TooManyResults)

        assertEquals(AppResult.Success(IncompleteReason.TooManyResults), refresh(1))
        assertFalse(combos.searches.value.getValue(1).isComplete)
    }

    @Test
    fun `broken update does not replace a complete result of the same deck`() = runTest {
        setDeck("A")
        succeed(entry("x", ComboCategory.INCLUDED, "A"), entry("y", ComboCategory.INCLUDED, "A"))
        refresh(1)

        succeed(entry("x", ComboCategory.INCLUDED, "A"), reason = IncompleteReason.Failed(AppError.Timeout))

        assertEquals(AppResult.Failure(AppError.Timeout), refresh(1))
        assertEquals(2, combos.searches.value.getValue(1).matches.size)

        // For a changed deck the old result is outdated anyway: the partial new one is better.
        setDeck("A", "B")
        assertEquals(AppResult.Success(IncompleteReason.Failed(AppError.Timeout)), refresh(1))
        assertEquals(1, combos.searches.value.getValue(1).matches.size)
    }

    @Test
    fun `deck without searchable cards sends nothing`() = runTest {
        decks.cards.value = mapOf(1L to listOf(TestData.deckCard(1, "Side", 1, DeckBoard.SIDEBOARD)))

        assertEquals(AppResult.Failure(AppError.EmptyDeckList), refresh(1))
        assertTrue(provider.queries.isEmpty())
    }

    @Test
    fun `storage failure is reported`() = runTest {
        setDeck("A")
        succeed()
        combos.writeFailure = AppError.Storage

        assertEquals(AppResult.Failure(AppError.Storage), refresh(1))
    }
}
