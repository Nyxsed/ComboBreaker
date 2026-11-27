package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeLinkImportSource
import ru.nyxsed.combobreaker.testutil.TestData

class FindNewDeckLinkUseCaseTest {

    private val decks = FakeDeckRepository()
    private val source = FakeLinkImportSource()
    private val find = FindNewDeckLinkUseCase(setOf(source), decks)

    private fun save(externalId: String) {
        val summary = TestData.summary(1, "Saved")
        decks.summaries.value = listOf(
            summary.copy(
                deck = summary.deck.copy(source = DeckSource(DeckSourceType.MOXFIELD, externalId = externalId)),
            ),
        )
    }

    @Test
    fun `a deck link is found alone or inside a message`() = runTest {
        assertEquals("https://moxfield.com/decks/abc", find("https://moxfield.com/decks/abc"))
        assertEquals(
            "https://www.moxfield.com/decks/AbC-1_x",
            find("look at this\n https://www.moxfield.com/decks/AbC-1_x  nice"),
        )
        assertEquals("nothing was requested", emptyList<String>(), source.imported)
    }

    @Test
    fun `other texts and links are ignored`() = runTest {
        listOf(null, "", "4 Opt", "https://example.org/decks/abc", "https://moxfield.com/users/abc").forEach {
            assertNull(it, find(it))
        }
    }

    @Test
    fun `a saved deck is recognized however its link is written`() = runTest {
        save("abc")

        assertNull(find("https://moxfield.com/decks/abc"))
        assertNull(find("http://www.moxfield.com/decks/abc/"))
        // Ids differ in case: that is another deck.
        assertEquals("https://moxfield.com/decks/ABC", find("https://moxfield.com/decks/ABC"))
    }

    @Test
    fun `without the library nothing is imported`() = runTest {
        decks.failure = AppError.Storage

        assertNull(find("https://moxfield.com/decks/abc"))
    }
}
