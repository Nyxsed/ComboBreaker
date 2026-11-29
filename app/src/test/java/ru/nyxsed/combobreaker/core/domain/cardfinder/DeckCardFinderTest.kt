package ru.nyxsed.combobreaker.core.domain.cardfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Decklist

class DeckCardFinderTest {

    private var nextCardId = 1L
    private val cardIds = mutableMapOf<String, Long>()

    private fun card(
        name: String,
        quantity: Int,
        board: DeckBoard = DeckBoard.MAIN,
        oracleId: String? = null,
        sourceKey: String? = null,
        setCode: String? = null,
    ) = DeckCard(
        card = Card(cardIds.getOrPut(name) { nextCardId++ }, name, oracleId = oracleId, sourceKey = sourceKey),
        quantity = quantity,
        board = board,
        printing = setCode?.let { CardPrinting(setCode = it) } ?: CardPrinting.Unknown,
    )

    private fun deck(id: Long, name: String, vararg cards: DeckCard) =
        Decklist(id, name, isActive = false, cards = cards.toList(), format = DeckFormat.PAUPER)

    private fun find(active: Decklist, vararg decks: Decklist) = DeckCardFinder.find(active, decks.toList())

    /** "Deck B: 1 MAIN" per card name. */
    private fun List<CardMatch>.summary(): Map<String, List<String>> = associate { match ->
        match.name to match.otherDecks.flatMap { deck ->
            deck.locations.map { "${deck.deckName}: ${it.quantity} ${it.board}" }
        }
    }

    @Test
    fun `the search starts from the cards of the active deck`() {
        val a = deck(1, "Deck A", card("Card X", 2))
        val b = deck(2, "Deck B", card("Card X", 1))
        val c = deck(3, "Deck C")
        val all = listOf(a, b, c)

        assertEquals(mapOf("Card X" to listOf("Deck B: 1 MAIN")), DeckCardFinder.find(a, all).summary())
        assertEquals(mapOf("Card X" to listOf("Deck A: 2 MAIN")), DeckCardFinder.find(b, all).summary())
        assertTrue(DeckCardFinder.find(c, all).isEmpty())
    }

    @Test
    fun `cards shared only by other decks are never reported`() {
        val matches = find(
            deck(1, "Active", card("Opt", 1)),
            deck(2, "B", card("Sol Ring", 1), card("Opt", 1)),
            deck(3, "C", card("Sol Ring", 1)),
        )

        assertEquals(setOf("Opt"), matches.map { it.name }.toSet())
    }

    @Test
    fun `quantities are listed per deck and never added up across decks`() {
        val match = find(
            deck(1, "Active", card("Opt", 4)),
            deck(2, "Zoo", card("Opt", 2, DeckBoard.SIDEBOARD)),
            deck(3, "burn", card("Opt", 1)),
            deck(4, "Without", card("Ponder", 4)),
        ).single()

        assertEquals(listOf("burn", "Zoo"), match.otherDecks.map { it.deckName })
        assertEquals(listOf(1, 2), match.otherDecks.map { it.locations.single().quantity })
        assertEquals(listOf(CardLocation(DeckBoard.MAIN, 4, emptyList())), match.activeLocations)
    }

    @Test
    fun `every counted section is searched on both sides and shown separately`() {
        val matches = find(
            deck(
                1, "Active",
                card("Commander card", 1, DeckBoard.COMMANDER),
                card("Companion card", 1, DeckBoard.COMPANION),
                card("Side card", 2, DeckBoard.SIDEBOARD),
            ),
            deck(
                2, "B",
                card("Commander card", 1),
                card("Companion card", 1, DeckBoard.SIDEBOARD),
                card("Side card", 1, DeckBoard.COMMANDER),
                card("Side card", 3, DeckBoard.SIDEBOARD),
                card("Side card", 2),
            ),
        )

        assertEquals(
            mapOf(
                "Commander card" to listOf("B: 1 MAIN"),
                "Companion card" to listOf("B: 1 SIDEBOARD"),
                "Side card" to listOf("B: 1 COMMANDER", "B: 2 MAIN", "B: 3 SIDEBOARD"),
            ),
            matches.summary(),
        )
    }

    @Test
    fun `maybeboard, tokens and other extra sections are not counted on either side`() {
        val uncounted = listOf(DeckBoard.MAYBEBOARD, DeckBoard.TOKENS, DeckBoard.ATTRACTIONS, DeckBoard.STICKERS)
        uncounted.forEach { board ->
            assertTrue(find(deck(1, "A", card("Opt", 1, board)), deck(2, "B", card("Opt", 1))).isEmpty())
            assertTrue(find(deck(1, "A", card("Opt", 1)), deck(2, "B", card("Opt", 1, board))).isEmpty())
        }
    }

    @Test
    fun `entries with zero copies are ignored`() {
        assertTrue(find(deck(1, "A", card("Opt", 1)), deck(2, "B", card("Opt", 0))).isEmpty())
    }

    @Test
    fun `a card in several sections of the active deck is one match`() {
        val matches = find(
            deck(1, "Active", card("Opt", 1, DeckBoard.SIDEBOARD), card("Opt", 3)),
            deck(2, "B", card("Opt", 1)),
        )

        assertEquals(
            listOf(DeckBoard.MAIN to 3, DeckBoard.SIDEBOARD to 1),
            matches.single().activeLocations.map { it.board to it.quantity },
        )
        assertEquals(1, matches.single().otherDecks.single().locations.single().quantity)
    }

    @Test
    fun `different printings are the same card and keep their printing information`() {
        val match = find(
            deck(1, "Active", card("Opt", 1, setCode = "XLN")),
            deck(2, "B", card("Opt", 2, setCode = "ELD")),
        ).single()

        assertEquals("XLN", match.printing.setCode)
        assertEquals("ELD", match.otherDecks.single().locations.single().printings.single().setCode)
    }

    @Test
    fun `cards of the active main deck come before those of its sideboard`() {
        val everything = deck(
            2, "B",
            card("Alpha", 1), card("Beta", 1), card("Gamma", 1), card("Delta", 1), card("Commander", 1),
        )
        val active = deck(
            1, "Active",
            card("Alpha", 1, DeckBoard.SIDEBOARD),
            card("Gamma", 1),
            card("Beta", 1, DeckBoard.SIDEBOARD),
            // In both: it belongs to the main deck.
            card("Delta", 1, DeckBoard.SIDEBOARD),
            card("Delta", 2),
            card("Commander", 1, DeckBoard.COMMANDER),
        )

        val matches = find(active, everything)

        assertEquals(listOf("Commander", "Delta", "Gamma", "Alpha", "Beta"), matches.map { it.name })
        assertEquals(
            listOf(DeckBoard.COMMANDER, DeckBoard.MAIN, DeckBoard.MAIN, DeckBoard.SIDEBOARD, DeckBoard.SIDEBOARD),
            matches.map { it.activeBoard },
        )
    }

    @Test
    fun `grouped by deck, every deck lists all the found cards it has, in the same order`() {
        val matches = find(
            deck(1, "Active", card("Side", 1, DeckBoard.SIDEBOARD), card("Main", 4), card("Only in zoo", 1)),
            deck(2, "Zoo", card("Side", 2), card("Only in zoo", 1), card("Main", 3, DeckBoard.SIDEBOARD)),
            deck(3, "burn", card("Side", 1), card("Not of the active deck", 4)),
        )

        val groups = DeckCardFinder.groupByDeck(matches)

        assertEquals(listOf("burn", "Zoo"), groups.map { it.deckName })
        assertEquals(listOf("Side"), groups[0].cards.map { it.match.name })
        assertEquals(listOf("Main", "Only in zoo", "Side"), groups[1].cards.map { it.match.name })
        // Quantities and sections are those of the listed deck.
        assertEquals(
            listOf(CardLocation(DeckBoard.SIDEBOARD, 3, emptyList())),
            groups[1].cards.first().locations,
        )
        assertTrue(DeckCardFinder.groupByDeck(emptyList()).isEmpty())
    }

    @Test
    fun `identifiers are preferred over names`() {
        val active = deck(
            1, "Active",
            card("Renamed", 1, oracleId = "o1"),
            card("Twin", 1, sourceKey = "moxfield:a"),
        )
        val other = deck(
            2, "B",
            card("Original", 1, oracleId = "o1"),
            card("Twin ", 1, sourceKey = "moxfield:b"),
        )

        assertEquals(mapOf("Renamed" to listOf("B: 1 MAIN")), find(active, other).summary())
    }

    @Test
    fun `the active deck is never one of the other decks and matches are sorted by name`() {
        val active = deck(1, "Active", card("Ponder", 1), card("brainstorm", 1))

        val matches = find(active, active, deck(2, "B", card("Ponder", 1), card("brainstorm", 1)))

        assertEquals(listOf("brainstorm", "Ponder"), matches.map { it.name })
        assertTrue(matches.all { match -> match.otherDecks.map { it.deckId } == listOf(2L) })
    }
}
