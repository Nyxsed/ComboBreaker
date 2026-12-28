package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardBatch
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource
import ru.nyxsed.combobreaker.testutil.FakeCardRepository
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Duration

/** Loading what Scryfall knows about the cards of a deck. */
class RefreshCardDataUseCaseTest {

    private val decks = FakeDeckRepository()
    private val cards = FakeCardRepository()
    private val source = FakeCardDataSource()
    private val useCase = RefreshCardDataUseCase(decks, cards, source)

    private fun deckWith(vararg entries: DeckCard) {
        decks.cards.value = mapOf(1L to entries.toList())
    }

    private fun entry(id: Long, name: String, board: DeckBoard = DeckBoard.MAIN, synced: Boolean = false) =
        DeckCard(Card(id, name, scryfallSyncedAt = if (synced) TestData.NOW else null), 1, board)

    @Test
    fun `cards Scryfall has not described yet get their data, the others are not asked`() = runTest {
        source.add("Opt")
        source.add("Duress")
        deckWith(entry(1, "Opt"), entry(2, "Duress", synced = true))

        val outcome = (useCase(1, CardRefreshScope.MISSING_DATA) as AppResult.Success).data

        assertEquals(listOf(listOf("Opt")), source.lookups)
        assertEquals(setOf(1L), cards.savedData.keys)
        assertEquals(1, outcome.updated)
    }

    @Test
    fun `cards Scryfall does not know are listed, not invented`() = runTest {
        source.add("Opt")
        deckWith(entry(1, "Opt"), entry(2, "Optt"))

        val outcome = (useCase(1, CardRefreshScope.MISSING_DATA) as AppResult.Success).data

        assertEquals(listOf("Optt"), outcome.notFound)
        assertEquals(setOf(1L), cards.savedData.keys)
    }

    @Test
    fun `a card listed under one face is found by its two faced name`() = runTest {
        source.add("Fire // Ice")
        deckWith(entry(1, "Fire"))

        val outcome = (useCase(1, CardRefreshScope.MISSING_DATA) as AppResult.Success).data

        assertTrue(outcome.notFound.isEmpty())
        assertEquals(setOf(1L), cards.savedData.keys)
    }

    @Test
    fun `tokens are not looked up and nothing is asked when nothing is missing`() = runTest {
        deckWith(entry(1, "Goblin", DeckBoard.TOKENS), entry(2, "Opt", synced = true))

        val outcome = (useCase(1, CardRefreshScope.MISSING_DATA) as AppResult.Success).data

        assertTrue(source.lookups.isEmpty())
        assertEquals(0, outcome.updated)
    }

    @Test
    fun `an update of everything asks about all cards and loads their rulings`() = runTest {
        val opt = source.add("Opt")
        source.add("Duress")
        source.rulingsOf[opt.id] = listOf(CardRuling("wotc", "2020-01-01", "Scry first."))
        deckWith(entry(1, "Opt", synced = true), entry(2, "Duress", synced = true))

        val outcome = (useCase(1, CardRefreshScope.EVERYTHING) as AppResult.Success).data

        assertEquals(listOf(listOf("Opt", "Duress")), source.lookups)
        assertEquals(2, outcome.updated)
        assertEquals(listOf(CardRuling("wotc", "2020-01-01", "Scry first.")), cards.observeRulings(1).first())
        // A card without rulings is stored as loaded, so that "none" differs from "not loaded".
        assertEquals(emptyList<CardRuling>(), cards.observeRulings(2).first())
    }

    @Test
    fun `more than seventy five cards are asked in several requests and progress is reported`() = runTest {
        val entries = (1L..80L).map { entry(it, "Card $it") }
        entries.forEach { source.add(it.card.name) }
        deckWith(*entries.toTypedArray())
        val progress = mutableListOf<CardRefreshProgress>()

        useCase(1, CardRefreshScope.MISSING_DATA) { progress += it }

        assertEquals(listOf(75, 5), source.lookups.map { it.size })
        assertEquals(CardRefreshProgress(0, 80), progress.first())
        assertEquals(CardRefreshProgress(80, 80), progress.last())
    }

    @Test
    fun `a failed request is reported and what was saved before it stays`() = runTest {
        val entries = (1L..80L).map { entry(it, "Card $it") }
        entries.take(75).forEach { source.add(it.card.name) }
        deckWith(*entries.toTypedArray())
        // The second request fails.
        val failing = object : CardDataSource by source {
            override suspend fun findByNames(names: List<String>): AppResult<CardBatch> =
                if (names.size < 75) AppResult.Failure(AppError.Network) else source.findByNames(names)
        }

        val result = RefreshCardDataUseCase(decks, cards, failing)(1, CardRefreshScope.MISSING_DATA)

        assertEquals(AppResult.Failure(AppError.Network), result)
        assertEquals(75, cards.savedData.size)
    }

    @Test
    fun `no connection while loading rulings stops the update, a refused card does not`() = runTest {
        source.add("Opt")
        deckWith(entry(1, "Opt", synced = true))
        source.rulingsFailure = AppError.Network
        assertEquals(AppResult.Failure(AppError.Network), useCase(1, CardRefreshScope.EVERYTHING))

        source.rulingsFailure = AppError.Remote(500)
        val outcome = (useCase(1, CardRefreshScope.EVERYTHING) as AppResult.Success).data
        assertEquals(1, outcome.rulingsFailed)
        assertEquals(1, outcome.updated)
    }

    @Test
    fun `one card is refreshed with its data and rulings`() = runTest {
        val opt = source.add("Opt")
        source.rulingsOf[opt.id] = listOf(CardRuling("wotc", "2020-01-01", "Scry."))
        val card = Card(1, "Opt")

        val outcome = (useCase.refreshCard(card) as AppResult.Success).data

        assertEquals(1, outcome.updated)
        assertEquals(setOf(1L), cards.savedData.keys)
        assertEquals(listOf("Scry."), cards.observeRulings(1).first().map { it.comment })
    }

    @Test
    fun `the whole library is refreshed from the cards its decks use`() = runTest {
        source.add("Opt")
        source.add("Duress")
        cards.inDecks = listOf(Card(1, "Opt", scryfallSyncedAt = TestData.NOW), Card(2, "Duress"))

        val outcome = (useCase.refreshLibrary() as AppResult.Success).data

        assertEquals(listOf(listOf("Opt", "Duress")), source.lookups)
        assertEquals(2, outcome.updated)
    }

    @Test
    fun `the stale library refresh asks only missing or old cards and loads no rulings`() = runTest {
        source.add("Fresh")
        source.add("Old")
        source.add("New")
        source.rulingsFailure = AppError.Network
        cards.inDecks = listOf(
            Card(1, "Fresh", scryfallSyncedAt = TestData.NOW.minus(Duration.ofHours(1))),
            Card(2, "Old", scryfallSyncedAt = TestData.NOW.minus(Duration.ofHours(25))),
            Card(3, "New"),
        )

        val outcome = (useCase.refreshStaleLibrary(TestData.NOW, Duration.ofHours(24)) as AppResult.Success).data

        assertEquals(listOf(listOf("Old", "New")), source.lookups)
        assertEquals(setOf(2L, 3L), cards.savedData.keys)
        assertEquals(2, outcome.updated)
    }

    @Test
    fun `an unreadable deck is a failure`() = runTest {
        decks.failure = AppError.Storage

        assertEquals(AppResult.Failure(AppError.Storage), useCase(1, CardRefreshScope.MISSING_DATA))
    }
}
