package ru.nyxsed.combobreaker.feature.decks.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.core.model.MtgColor

/** The rules of formats: size, copies, legality, commanders and color identity. */
class DeckValidatorTest {

    private var nextId = 1L

    private fun card(
        name: String,
        quantity: Int,
        board: DeckBoard = DeckBoard.MAIN,
        format: DeckFormat = DeckFormat.MODERN,
        legality: Legality? = Legality.LEGAL,
        typeLine: String = "Instant",
        identity: Set<MtgColor> = emptySet(),
        text: String? = null,
    ) = DeckCard(
        Card(
            id = nextId++,
            name = name,
            typeLine = typeLine,
            oracleText = text,
            colorIdentity = identity,
            legalities = legality?.let { mapOf(format to it) }.orEmpty(),
        ),
        quantity,
        board,
    )

    /** Basic lands are never limited and fit every identity, so they pad a deck to its size. */
    private fun wastes(quantity: Int, board: DeckBoard = DeckBoard.MAIN, format: DeckFormat = DeckFormat.MODERN) =
        card("Wastes", quantity, board, format, typeLine = "Basic Land")

    private fun validate(format: DeckFormat, vararg cards: DeckCard) = DeckValidator.validate(format, cards.toList())

    @Test
    fun `a legal sixty card deck has no issues`() {
        assertTrue(validate(DeckFormat.MODERN, wastes(56), card("Opt", 4)).isClean)
    }

    @Test
    fun `a constructed main deck needs sixty cards`() {
        val result = validate(DeckFormat.MODERN, wastes(55), card("Opt", 4))

        assertEquals(listOf(DeckIssue.TooFewCards(have = 59, minimum = 60)), result.issues)
    }

    @Test
    fun `the sideboard with the companion holds at most fifteen cards`() {
        val result = validate(
            DeckFormat.MODERN,
            wastes(60),
            card("Duress", 4, DeckBoard.SIDEBOARD),
            wastes(11, DeckBoard.SIDEBOARD),
            card("Lurrus", 1, DeckBoard.COMPANION),
        )

        assertEquals(listOf(DeckIssue.SideboardTooLarge(have = 16, maximum = 15)), result.issues)
    }

    @Test
    fun `copies of one card are counted over the main deck and the sideboard`() {
        val result = validate(
            DeckFormat.MODERN,
            wastes(57),
            card("Opt", 3),
            card("Opt", 2, DeckBoard.SIDEBOARD),
        )

        assertEquals(listOf(DeckIssue.TooManyCopies("Opt", have = 5, maximum = 4)), result.issues)
    }

    @Test
    fun `a card whose text allows any number is not limited`() {
        val rats = card("Relentless Rats", 30, text = "A deck can have any number of cards named Relentless Rats.")

        assertTrue(validate(DeckFormat.MODERN, rats, wastes(30)).isClean)
    }

    @Test
    fun `a banned card and a card outside the format are reported differently`() {
        val result = validate(
            DeckFormat.MODERN,
            wastes(58),
            card("Mental Misstep", 1, legality = Legality.BANNED),
            card("Old Card", 1, legality = Legality.NOT_LEGAL),
        )

        assertEquals(
            listOf(
                DeckIssue.NotLegal("Mental Misstep", Legality.BANNED),
                DeckIssue.NotLegal("Old Card", Legality.NOT_LEGAL),
            ),
            result.issues,
        )
    }

    @Test
    fun `the legality of another format does not matter`() {
        // The card is banned in Legacy but legal in Modern, which is the deck's format.
        val legacyBanned = card("Opt", 1, format = DeckFormat.LEGACY, legality = Legality.BANNED)
        val modernLegal = legacyBanned.copy(card = legacyBanned.card.copy(legalities = legacyBanned.card.legalities + (DeckFormat.MODERN to Legality.LEGAL)))

        assertTrue(validate(DeckFormat.MODERN, wastes(59), modernLegal).isClean)
    }

    @Test
    fun `a restricted card may have one copy in Vintage`() {
        val one = validate(DeckFormat.VINTAGE, wastes(59, format = DeckFormat.VINTAGE), card("Sol Ring", 1, format = DeckFormat.VINTAGE, legality = Legality.RESTRICTED))
        val two = validate(DeckFormat.VINTAGE, wastes(58, format = DeckFormat.VINTAGE), card("Sol Ring", 2, format = DeckFormat.VINTAGE, legality = Legality.RESTRICTED))

        assertTrue(one.isClean)
        assertEquals(listOf(DeckIssue.RestrictedCopies("Sol Ring", have = 2)), two.issues)
    }

    @Test
    fun `cards without data from Scryfall are a warning, not an error, and not passed as fine`() {
        val result = validate(DeckFormat.MODERN, wastes(59), card("Mystery", 1, legality = null))

        assertEquals(listOf(DeckIssue.UnverifiedCards(listOf("Mystery"))), result.issues)
        assertTrue(result.errors.isEmpty())
        assertFalse(result.isClean)
    }

    @Test
    fun `a format the app cannot check is not judged`() {
        assertTrue(validate(DeckFormat.OTHER, card("Anything", 9, legality = null)).isClean)
    }

    @Test
    fun `tokens and other side sections are not part of the deck`() {
        val result = validate(
            DeckFormat.MODERN,
            wastes(60),
            card("Goblin", 20, DeckBoard.TOKENS, legality = Legality.BANNED),
        )

        assertTrue(result.isClean)
    }

    private fun commanderDeck(
        main: Int,
        commanders: Int = 1,
        vararg extra: DeckCard,
        format: DeckFormat = DeckFormat.COMMANDER,
        commanderIdentity: Set<MtgColor> = setOf(MtgColor.RED),
    ): List<DeckCard> = buildList {
        add(card("Commander", commanders, DeckBoard.COMMANDER, format, typeLine = "Legendary Creature", identity = commanderIdentity))
        add(wastes(main, format = format))
        addAll(extra)
    }

    @Test
    fun `a commander deck is exactly one hundred cards with the commander`() {
        assertTrue(DeckValidator.validate(DeckFormat.COMMANDER, commanderDeck(main = 99)).isClean)
        assertEquals(
            listOf(DeckIssue.WrongDeckSize(have = 99, expected = 100)),
            DeckValidator.validate(DeckFormat.COMMANDER, commanderDeck(main = 98)).issues,
        )
        assertEquals(
            listOf(DeckIssue.WrongDeckSize(have = 101, expected = 100)),
            DeckValidator.validate(DeckFormat.COMMANDER, commanderDeck(main = 100)).issues,
        )
    }

    @Test
    fun `a commander deck needs one or two commanders`() {
        val none = DeckValidator.validate(DeckFormat.COMMANDER, listOf(wastes(100, format = DeckFormat.COMMANDER)))
        val three = DeckValidator.validate(DeckFormat.COMMANDER, commanderDeck(main = 97, commanders = 3))

        assertTrue(DeckIssue.WrongCommanderCount(0, 1, 2) in none.issues)
        assertTrue(DeckIssue.WrongCommanderCount(3, 1, 2) in three.issues)
    }

    @Test
    fun `singleton formats allow one copy of a card but any number of basic lands`() {
        val bolt = card("Lightning Bolt", 2, format = DeckFormat.COMMANDER, identity = setOf(MtgColor.RED))

        val result = DeckValidator.validate(DeckFormat.COMMANDER, commanderDeck(main = 97, extra = arrayOf(bolt)))

        assertEquals(listOf(DeckIssue.TooManyCopies("Lightning Bolt", have = 2, maximum = 1)), result.issues)
    }

    @Test
    fun `a card outside the commander's color identity is reported`() {
        val counterspell = card("Counterspell", 1, format = DeckFormat.COMMANDER, identity = setOf(MtgColor.BLUE))
        val bolt = card("Lightning Bolt", 1, format = DeckFormat.COMMANDER, identity = setOf(MtgColor.RED))

        val result = DeckValidator.validate(DeckFormat.COMMANDER, commanderDeck(main = 97, extra = arrayOf(counterspell, bolt)))

        assertEquals(listOf(DeckIssue.OutsideColorIdentity("Counterspell")), result.issues)
    }

    @Test
    fun `color identity is not judged while the commander is unknown`() {
        val unknownCommander = DeckCard(Card(1, "Commander"), 1, DeckBoard.COMMANDER)
        val blue = card("Counterspell", 1, format = DeckFormat.COMMANDER, identity = setOf(MtgColor.BLUE))

        val result = DeckValidator.validate(DeckFormat.COMMANDER, listOf(unknownCommander, wastes(98, format = DeckFormat.COMMANDER), blue))

        assertTrue(result.issues.none { it is DeckIssue.OutsideColorIdentity })
        assertTrue(result.issues.any { it is DeckIssue.UnverifiedCards })
    }

    @Test
    fun `Brawl and Standard Brawl have sixty cards`() {
        assertTrue(DeckValidator.validate(DeckFormat.BRAWL, commanderDeck(main = 59, format = DeckFormat.BRAWL)).isClean)
        assertTrue(DeckValidator.validate(DeckFormat.STANDARD_BRAWL, commanderDeck(main = 59, format = DeckFormat.STANDARD_BRAWL)).isClean)
        assertEquals(
            listOf(DeckIssue.WrongDeckSize(have = 100, expected = 60)),
            DeckValidator.validate(DeckFormat.BRAWL, commanderDeck(main = 99, format = DeckFormat.BRAWL)).issues,
        )
        assertEquals(
            listOf(DeckIssue.WrongDeckSize(have = 100, expected = 60)),
            DeckValidator.validate(DeckFormat.STANDARD_BRAWL, commanderDeck(main = 99, format = DeckFormat.STANDARD_BRAWL)).issues,
        )
    }

    @Test
    fun `Oathbreaker needs one oathbreaker and one signature spell in sixty cards`() {
        val deck = listOf(
            card("Oathbreaker", 1, DeckBoard.COMMANDER, DeckFormat.OATHBREAKER, identity = setOf(MtgColor.RED)),
            card("Spell", 1, DeckBoard.SIGNATURE_SPELLS, DeckFormat.OATHBREAKER, identity = setOf(MtgColor.RED)),
            wastes(58, format = DeckFormat.OATHBREAKER),
        )

        assertTrue(DeckValidator.validate(DeckFormat.OATHBREAKER, deck).isClean)
        assertEquals(
            listOf(DeckIssue.WrongDeckSize(59, 60), DeckIssue.WrongSignatureSpellCount(0)),
            DeckValidator.validate(DeckFormat.OATHBREAKER, deck.filter { it.board != DeckBoard.SIGNATURE_SPELLS }).issues,
        )
    }

    @Test
    fun `issues of a card are found whichever way its name is written`() {
        val result = validate(DeckFormat.MODERN, wastes(58), card("Fire // Ice", 1, legality = Legality.BANNED))

        assertEquals(1, result.issuesOf("Fire").size)
        assertEquals(1, result.issuesOf("fire // ice").size)
        assertTrue(result.issuesOf("Opt").isEmpty())
    }
}
