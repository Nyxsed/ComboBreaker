package ru.nyxsed.combobreaker.core.domain.deck

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.testutil.TestData

class DeckLibraryFilterTest {

    private val decks = listOf(
        TestData.summary(1, "Izzet Murktide", DeckFormat.MODERN),
        TestData.summary(2, "Atraxa Superfriends", DeckFormat.COMMANDER),
        TestData.summary(3, "Mono-Red Burn", DeckFormat.MODERN),
    )

    @Test
    fun `search is case-insensitive substring of the name`() {
        assertEquals(listOf(1L), DeckLibraryFilter.apply(decks, "  murk ", null).map { it.deck.id })
    }

    @Test
    fun `format filter combines with search`() {
        assertEquals(listOf(1L, 3L), DeckLibraryFilter.apply(decks, "", DeckFormat.MODERN).map { it.deck.id })
        assertEquals(listOf(3L), DeckLibraryFilter.apply(decks, "burn", DeckFormat.MODERN).map { it.deck.id })
        assertEquals(emptyList<Long>(), DeckLibraryFilter.apply(decks, "burn", DeckFormat.COMMANDER).map { it.deck.id })
    }

    @Test
    fun `available formats follow enum order and contain only present formats`() {
        assertEquals(listOf(DeckFormat.MODERN, DeckFormat.COMMANDER), DeckLibraryFilter.availableFormats(decks))
    }
}
