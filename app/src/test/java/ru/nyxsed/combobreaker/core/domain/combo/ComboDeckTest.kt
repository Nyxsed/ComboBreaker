package ru.nyxsed.combobreaker.core.domain.combo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.integration.ComboQuery
import ru.nyxsed.combobreaker.core.domain.integration.ComboQueryCard
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboTemplate
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MissingCard
import ru.nyxsed.combobreaker.core.model.MissingPieces
import ru.nyxsed.combobreaker.testutil.TestData

class ComboDeckTest {

    private fun cards(vararg entries: Triple<String, Int, DeckBoard>) =
        entries.mapIndexed { index, (name, quantity, board) ->
            TestData.deckCard(index.toLong(), name, quantity, board)
        }

    @Test
    fun `searched deck is commanders and main deck only, with quantities`() {
        val query = ComboDeck.query(
            cards(
                Triple("Atraxa", 1, DeckBoard.COMMANDER),
                Triple("Island", 7, DeckBoard.MAIN),
                Triple("Signature", 1, DeckBoard.SIGNATURE_SPELLS),
                Triple("Side", 2, DeckBoard.SIDEBOARD),
                Triple("Maybe", 1, DeckBoard.MAYBEBOARD),
                Triple("Companion", 1, DeckBoard.COMPANION),
                Triple("Token", 1, DeckBoard.TOKENS),
                Triple("Attraction", 1, DeckBoard.ATTRACTIONS),
            ),
        )

        assertEquals(listOf(ComboQueryCard("Atraxa", 1)), query.commanders)
        assertEquals(listOf(ComboQueryCard("Island", 7), ComboQueryCard("Signature", 1)), query.main)
    }

    @Test
    fun `fingerprint changes only with the searched composition`() {
        val base = cards(Triple("Atraxa", 1, DeckBoard.COMMANDER), Triple("Island", 7, DeckBoard.MAIN))
        fun fingerprint(list: List<ru.nyxsed.combobreaker.core.model.DeckCard>) =
            ComboDeck.fingerprint(ComboDeck.query(list))

        assertEquals(fingerprint(base), fingerprint(base.reversed()))
        assertEquals(fingerprint(base), fingerprint(base + cards(Triple("Side", 3, DeckBoard.SIDEBOARD))))
        assertNotEquals(fingerprint(base), fingerprint(base + cards(Triple("Opt", 1, DeckBoard.MAIN))))
        assertNotEquals(
            fingerprint(base),
            fingerprint(cards(Triple("Atraxa", 1, DeckBoard.COMMANDER), Triple("Island", 8, DeckBoard.MAIN))),
        )
        // The same cards with another commander are another deck.
        assertNotEquals(
            fingerprint(base),
            fingerprint(cards(Triple("Atraxa", 1, DeckBoard.MAIN), Triple("Island", 7, DeckBoard.COMMANDER))),
        )
    }

    private fun combo(vararg cards: ComboCard, templates: List<ComboTemplate> = emptyList()) =
        Combo(id = "1", cards = cards.toList(), templates = templates, url = "")

    private val deck = ComboQuery(
        commanders = listOf(ComboQueryCard("Lim-Dûl's Vault", 1)),
        main = listOf(ComboQueryCard("Sol Ring", 1), ComboQueryCard("Relentless Rats", 3)),
    )

    @Test
    fun `missing card is found by name ignoring case and accents`() {
        val missing = ComboDeck.missingPieces(
            ComboCategory.ALMOST_INCLUDED,
            combo(ComboCard("lim-dul's vault"), ComboCard("SOL RING"), ComboCard("Mana Vault")),
            deck,
        )

        assertEquals(MissingPieces(cards = listOf(MissingCard("Mana Vault", 1))), missing)
    }

    @Test
    fun `missing copies are counted`() {
        val missing = ComboDeck.missingPieces(
            ComboCategory.ALMOST_INCLUDED, combo(ComboCard("Relentless Rats", quantity = 4)), deck,
        )

        assertEquals(listOf(MissingCard("Relentless Rats", 1)), missing.cards)
    }

    @Test
    fun `with all cards present the missing piece is a template`() {
        val missing = ComboDeck.missingPieces(
            ComboCategory.ALMOST_INCLUDED,
            combo(ComboCard("Sol Ring"), templates = listOf(ComboTemplate("Sacrifice outlet"))),
            deck,
        )

        assertEquals(MissingPieces(templates = listOf("Sacrifice outlet")), missing)
    }

    @Test
    fun `complete categories miss nothing`() {
        val incomplete = combo(ComboCard("Not In Deck"))

        assertTrue(ComboDeck.missingPieces(ComboCategory.INCLUDED, incomplete, deck).isEmpty)
        assertTrue(ComboDeck.missingPieces(ComboCategory.INCLUDED_BY_CHANGING_COMMANDERS, incomplete, deck).isEmpty)
    }

    @Test
    fun `only commander family formats are considered covered`() {
        assertTrue(ComboDeck.isCommanderFormat(DeckFormat.COMMANDER))
        assertTrue(ComboDeck.isCommanderFormat(DeckFormat.PAUPER_COMMANDER))
        assertFalse(ComboDeck.isCommanderFormat(DeckFormat.MODERN))
        assertFalse(ComboDeck.isCommanderFormat(DeckFormat.BRAWL))
        assertFalse(ComboDeck.isCommanderFormat(DeckFormat.OTHER))
    }
}
