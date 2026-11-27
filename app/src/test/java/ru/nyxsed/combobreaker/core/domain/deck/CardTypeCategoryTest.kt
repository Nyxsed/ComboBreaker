package ru.nyxsed.combobreaker.core.domain.deck

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.feature.decks.details.toBoardSections

class CardTypeCategoryTest {

    private var nextId = 1L

    private fun card(name: String, type: String?, board: DeckBoard = DeckBoard.MAIN) =
        DeckCard(Card(nextId++, name, typeLine = type), 1, board)

    @Test
    fun `cards are ordered by type, then by name`() {
        val cards = listOf(
            card("Forest", "Basic Land — Forest"),
            card("Rancor", "Enchantment — Aura"),
            card("Sol Ring", "Artifact"),
            card("opt", "Instant"),
            card("Brainstorm", "Instant"),
            card("Ponder", "Sorcery"),
            card("Zombie", "Creature — Zombie"),
            card("Ape", "Legendary Creature — Ape"),
            card("Jace", "Legendary Planeswalker — Jace"),
            card("Invasion", "Battle — Siege"),
        )

        val groups = cards.groupByType()

        assertEquals(CardTypeCategory.entries.toList(), groups.map { it.category })
        assertEquals(
            listOf(
                "Jace", "Ape", "Zombie", "Ponder", "Brainstorm", "opt", "Sol Ring", "Rancor", "Forest", "Invasion",
            ),
            groups.flatMap { group -> group.cards.map { it.card.name } },
        )
    }

    @Test
    fun `a card with several types is listed once, in the first of them`() {
        fun category(type: String) = CardTypeCategory.of(Card(1, "X", typeLine = type))

        assertEquals(CardTypeCategory.CREATURE, category("Artifact Creature — Golem"))
        assertEquals(CardTypeCategory.CREATURE, category("Enchantment Creature — God"))
        assertEquals(CardTypeCategory.CREATURE, category("Land Creature — Forest Dryad"))
        assertEquals(CardTypeCategory.ARTIFACT, category("Artifact Land"))
        assertEquals(CardTypeCategory.INSTANT, category("Kindred Instant — Goblin"))
        // The front face decides.
        assertEquals(CardTypeCategory.CREATURE, category("Creature — Dragon // Sorcery — Omen"))
        assertEquals(1, listOf(card("Golem", "Artifact Creature — Golem")).groupByType().sumOf { it.cards.size })
    }

    @Test
    fun `without type data only basic lands are known`() {
        assertEquals(CardTypeCategory.LAND, CardTypeCategory.of(Card(1, "Forest")))
        assertEquals(CardTypeCategory.LAND, CardTypeCategory.of(Card(1, "snow-covered island")))
        assertEquals(CardTypeCategory.OTHER, CardTypeCategory.of(Card(1, "Lightning Bolt")))
    }

    @Test
    fun `deck sections are sorted separately and never mixed`() {
        val sections = listOf(
            card("Side creature", "Creature", DeckBoard.SIDEBOARD),
            card("Main land", "Land"),
            card("Commander", "Legendary Creature", DeckBoard.COMMANDER),
            card("Main instant", "Instant"),
            card("Side walker", "Planeswalker", DeckBoard.SIDEBOARD),
        ).toBoardSections()

        assertEquals(listOf(DeckBoard.COMMANDER, DeckBoard.MAIN, DeckBoard.SIDEBOARD), sections.map { it.board })
        assertEquals(
            listOf(
                listOf("Commander"),
                listOf("Main instant", "Main land"),
                listOf("Side walker", "Side creature"),
            ),
            sections.map { section -> section.groups.flatMap { group -> group.cards.map { it.card.name } } },
        )
    }
}
