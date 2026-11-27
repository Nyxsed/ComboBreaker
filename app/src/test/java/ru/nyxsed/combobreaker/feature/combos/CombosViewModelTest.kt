package ru.nyxsed.combobreaker.feature.combos

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderEntry
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderResult
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveDeckCombosUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshDeckCombosUseCase
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.combos.list.CombosData
import ru.nyxsed.combobreaker.feature.combos.list.CombosViewModel
import ru.nyxsed.combobreaker.testutil.FakeComboProvider
import ru.nyxsed.combobreaker.testutil.FakeComboRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import ru.nyxsed.combobreaker.testutil.TestData

@OptIn(ExperimentalCoroutinesApi::class)
class CombosViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val combos = FakeComboRepository()
    private val provider = FakeComboProvider()

    private fun setDeck(format: DeckFormat = DeckFormat.COMMANDER, isActive: Boolean = false) {
        decks.decks.value = mapOf(1L to TestData.deck(1, "Deck", format, isActive))
        decks.cards.value = mapOf(1L to listOf(TestData.deckCard(1, "A", 1, DeckBoard.MAIN)))
    }

    private fun entry(id: String, category: ComboCategory) =
        ComboProviderEntry(category, Combo(id = id, cards = emptyList(), url = ""))

    private fun TestScope.createViewModel(deckId: Long? = 1): CombosViewModel {
        val handle = SavedStateHandle(if (deckId == null) emptyMap() else mapOf("deckId" to deckId))
        val viewModel = CombosViewModel(
            handle,
            decks,
            ObserveDeckCombosUseCase(decks, combos),
            RefreshDeckCombosUseCase(decks, combos, provider, TestData.CLOCK),
            provider,
        )
        // Keeps the WhileSubscribed state flow active, like the screen does.
        viewModel.uiState.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        return viewModel
    }

    private val CombosViewModel.data: CombosData
        get() = (uiState.value.content as UiState.Success).data

    @Test
    fun `commander deck without cache is searched once and shows progress`() = runTest {
        setDeck()
        provider.gate = CompletableDeferred()
        val viewModel = createViewModel()

        assertTrue(viewModel.uiState.value.search.isSearching)
        viewModel.onRefresh()
        assertEquals(1, provider.queries.size)

        provider.gate!!.complete(Unit)

        assertFalse(viewModel.uiState.value.search.isSearching)
        assertEquals(1, provider.queries.size)
    }

    @Test
    fun `cached result is shown without a request`() = runTest {
        setDeck()
        createViewModel()
        assertEquals(1, provider.queries.size)

        // Opening the tab again.
        val reopened = createViewModel()

        assertEquals(1, provider.queries.size)
        assertEquals(emptyList<Any>(), reopened.data.combos.saved!!.matches)
    }

    @Test
    fun `outdated cache is marked and updated only on request`() = runTest {
        setDeck()
        val viewModel = createViewModel()

        decks.cards.value = mapOf(1L to listOf(TestData.deckCard(1, "A", 2, DeckBoard.MAIN)))

        assertTrue(viewModel.data.combos.isOutdated)
        assertEquals(1, provider.queries.size)

        viewModel.onRefresh()
        assertFalse(viewModel.data.combos.isOutdated)
        assertEquals(2, provider.queries.size)
    }

    @Test
    fun `other formats are not searched automatically`() = runTest {
        setDeck(DeckFormat.MODERN)
        val viewModel = createViewModel()

        assertFalse(viewModel.data.isCommanderFormat)
        assertTrue(provider.queries.isEmpty())

        viewModel.onRefresh()
        assertEquals(1, provider.queries.size)
    }

    @Test
    fun `categories are never mixed`() = runTest {
        setDeck()
        provider.result = AppResult.Success(
            ComboProviderResult(
                listOf(
                    entry("full", ComboCategory.INCLUDED),
                    entry("short", ComboCategory.ALMOST_INCLUDED),
                    entry("colors", ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS),
                    entry("full2", ComboCategory.INCLUDED),
                ),
            ),
        )
        val viewModel = createViewModel()

        assertEquals(ComboCategory.INCLUDED, viewModel.uiState.value.selectedCategory)
        assertEquals(listOf("full", "full2"), viewModel.data.matches(ComboCategory.INCLUDED).map { it.combo.id })
        assertEquals(listOf("short"), viewModel.data.matches(ComboCategory.ALMOST_INCLUDED).map { it.combo.id })
        // Empty categories other than the two main ones are not offered.
        assertEquals(
            listOf(ComboCategory.INCLUDED, ComboCategory.ALMOST_INCLUDED, ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS),
            viewModel.data.categories,
        )

        viewModel.onCategorySelected(ComboCategory.ALMOST_INCLUDED)
        assertEquals(ComboCategory.ALMOST_INCLUDED, viewModel.uiState.value.selectedCategory)
    }

    @Test
    fun `error is shown without repeating the request, retry works`() = runTest {
        setDeck()
        provider.result = AppResult.Failure(AppError.RateLimited(30))
        val viewModel = createViewModel()

        assertEquals(AppError.RateLimited(30), viewModel.uiState.value.search.error)
        assertNull(viewModel.data.combos.saved)
        // A change of the deck must not trigger another automatic request.
        decks.cards.value = mapOf(1L to listOf(TestData.deckCard(2, "B", 1, DeckBoard.MAIN)))
        assertEquals(1, provider.queries.size)

        provider.result = AppResult.Success(ComboProviderResult(emptyList()))
        viewModel.onRefresh()
        assertNull(viewModel.uiState.value.search.error)
        assertTrue(viewModel.data.combos.saved != null)
    }

    @Test
    fun `combos tab follows the active deck`() = runTest {
        setDeck(isActive = false)
        val viewModel = createViewModel(deckId = null)

        assertEquals(UiState.Empty, viewModel.uiState.value.content)

        decks.setActiveDeck(1)

        assertEquals(1L, viewModel.data.deck.id)
    }

    private fun named(id: String, category: ComboCategory, vararg cards: String) =
        ComboProviderEntry(category, Combo(id = id, cards = cards.map { ComboCard(it) }, url = ""))

    private fun seedMixedResult() {
        provider.result = AppResult.Success(
            ComboProviderResult(
                listOf(
                    named("oracle", ComboCategory.INCLUDED, "Demonic Consultation", "Thassa's Oracle"),
                    named("bond", ComboCategory.INCLUDED, "Sanguine Bond", "Exquisite Blood"),
                ) + ComboCategory.entries.filter { it != ComboCategory.INCLUDED }
                    .map { named(it.name, it, "Thassa's Oracle", "Something else") },
            ),
        )
    }

    private fun CombosViewModel.visibleIds() = uiState.value.visibleCompleteMatches.map { it.combo.id }

    @Test
    fun `combos tab shows complete combos only, the deck page keeps every category`() = runTest {
        setDeck(isActive = true)
        seedMixedResult()

        val tab = createViewModel(deckId = null)
        assertTrue(tab.uiState.value.onlyComplete)
        assertEquals(listOf("oracle", "bond"), tab.visibleIds())

        val deckPage = createViewModel(deckId = 1)
        assertFalse(deckPage.uiState.value.onlyComplete)
        assertEquals(ComboCategory.entries.toList(), deckPage.data.categories)
        assertEquals(1, deckPage.data.matches(ComboCategory.ALMOST_INCLUDED).size)
        assertEquals(1, deckPage.data.matches(ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS).size)
    }

    @Test
    fun `search by card filters loaded complete combos without new requests`() = runTest {
        setDeck(isActive = true)
        seedMixedResult()
        val viewModel = createViewModel(deckId = null)

        viewModel.onCardQueryChange("thas")
        // Potential combos with the card do not appear.
        assertEquals(listOf("oracle"), viewModel.visibleIds())
        viewModel.onCardQueryChange("BLOOD")
        assertEquals(listOf("bond"), viewModel.visibleIds())
        viewModel.onCardQueryChange("Something else")
        assertEquals(emptyList<String>(), viewModel.visibleIds())
        assertEquals(2, viewModel.uiState.value.completeMatches.size)
        viewModel.onCardQueryChange("")
        assertEquals(listOf("oracle", "bond"), viewModel.visibleIds())

        assertEquals(1, provider.queries.size)
    }

    @Test
    fun `another active deck starts with an empty search`() = runTest {
        setDeck(isActive = true)
        decks.decks.value = decks.decks.value + (2L to TestData.deck(2, "Second", DeckFormat.MODERN))
        val viewModel = createViewModel(deckId = null)
        viewModel.onCardQueryChange("oracle")

        decks.setActiveDeck(2)

        assertEquals(2L, viewModel.data.deck.id)
        assertEquals("", viewModel.uiState.value.cardQuery)
    }

    @Test
    fun `missing deck is NotFound`() = runTest {
        val viewModel = createViewModel(deckId = 42)

        assertEquals(UiState.Error(AppError.NotFound), viewModel.uiState.value.content)
    }
}
