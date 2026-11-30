package ru.nyxsed.combobreaker.core.domain.deck

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckCard

/**
 * Main card type used to order a deck list. Declaration order is both the display order and the
 * priority: a card with several types belongs to the first one it has (an artifact creature is a
 * creature).
 */
enum class CardTypeCategory(private val typeName: String?) {
    PLANESWALKER("planeswalker"),
    CREATURE("creature"),
    SORCERY("sorcery"),
    INSTANT("instant"),
    ARTIFACT("artifact"),
    ENCHANTMENT("enchantment"),
    LAND("land"),

    /** Any other type, or a card without type data. */
    OTHER(null),
    ;

    companion object {
        /** Known without type data, e.g. in decks imported from a text list. */
        private val BASIC_LAND_NAMES = listOf("Plains", "Island", "Swamp", "Mountain", "Forest")
            .flatMap { listOf(it, "Snow-Covered $it") }
            .plus(listOf("Wastes", "Snow-Covered Wastes"))
            .map(CardNames::normalize)
            .toSet()

        fun of(card: Card): CardTypeCategory {
            val types = cardTypes(card.typeLine)
            if (types.isEmpty()) {
                return if (CardNames.normalize(card.name) in BASIC_LAND_NAMES) LAND else OTHER
            }
            return entries.firstOrNull { it.typeName in types } ?: OTHER
        }

        /** Whether the card is a basic land, Snow-Covered ones included. */
        fun isBasicLand(card: Card): Boolean =
            CardNames.normalize(card.name) in BASIC_LAND_NAMES ||
                (card.typeLine?.startsWith("Basic ") == true && isLand(card))

        /** Whether the card is a land (also an artifact land or a land creature). */
        fun isLand(card: Card): Boolean {
            val types = cardTypes(card.typeLine)
            return if (types.isEmpty()) of(card) == LAND else LAND.typeName in types
        }

        /**
         * Words before the dash of the front face: `Legendary Artifact Creature — Golem` gives
         * legendary, artifact, creature. For `A // B` cards the front face counts, so a spell
         * with a land on its back is not a land.
         */
        private fun cardTypes(typeLine: String?): Set<String> = typeLine.orEmpty()
            .substringBefore("//")
            .substringBefore('—')
            .substringBefore(" - ")
            .lowercase()
            .split(' ')
            .filter { it.isNotBlank() }
            .toSet()
    }
}

/** Cards of one type inside one deck section, ordered by name. */
data class CardGroup(
    val category: CardTypeCategory,
    val cards: List<DeckCard>,
) {
    val totalQuantity: Int get() = cards.sumOf { it.quantity }
}

/**
 * Orders the cards of **one** deck section by type, then by name. Every entry appears exactly
 * once; empty types are left out.
 */
fun List<DeckCard>.groupByType(): List<CardGroup> {
    val byCategory = groupBy { CardTypeCategory.of(it.card) }
    return CardTypeCategory.entries.mapNotNull { category ->
        byCategory[category]?.let { cards ->
            CardGroup(category, cards.sortedWith(compareBy<DeckCard> { it.card.name.lowercase() }.thenBy { it.card.id }))
        }
    }
}
