package ru.nyxsed.combobreaker.core.model

import kotlinx.serialization.Serializable
import java.time.Instant

/*
 * Combos as reported by a combo database. The classes are serializable because search results are
 * cached locally. Adding a field with a default keeps old caches readable; any other change
 * requires bumping the cache format version.
 */

/**
 * How a combo relates to the searched deck. Declaration order is the display order.
 * "One piece short" means exactly one card copy or one required card kind is missing.
 * Stored in the database by [name].
 */
enum class ComboCategory {
    /** Everything is in the deck: the combo works as the deck is. */
    INCLUDED,

    /** All cards are in the deck, but another card would have to be the commander. */
    INCLUDED_BY_CHANGING_COMMANDERS,

    /** One piece short; fits the deck's colors. */
    ALMOST_INCLUDED,

    /** One piece short and needs colors the deck does not have. */
    ALMOST_INCLUDED_BY_ADDING_COLORS,

    /** One piece short and needs another commander. */
    ALMOST_INCLUDED_BY_CHANGING_COMMANDERS,

    /** One piece short, needs more colors and another commander. */
    ALMOST_INCLUDED_BY_ADDING_COLORS_AND_CHANGING_COMMANDERS,
    ;

    /** No card has to be added to the deck. */
    val hasAllPieces: Boolean get() = this == INCLUDED || this == INCLUDED_BY_CHANGING_COMMANDERS
}

@Serializable
data class Combo(
    /** Identifier in the combo database. */
    val id: String,
    /** Specific cards of the combo. Databases do not name combos: this list identifies one. */
    val cards: List<ComboCard>,
    /** Requirements satisfiable by any card of a kind, e.g. "a free sacrifice outlet". */
    val templates: List<ComboTemplate> = emptyList(),
    /** What the combo achieves. */
    val results: List<String> = emptyList(),
    /** Step by step description, one step per line. */
    val steps: String = "",
    val manaNeeded: String = "",
    val easyPrerequisites: String = "",
    val notablePrerequisites: String = "",
    val notes: String = "",
    /** Color identity as mana symbols, e.g. `UB`; `C` for colorless. */
    val colorIdentity: String = "",
    /** `false` if the database says the combo is not legal in Commander. */
    val isLegalInCommander: Boolean = true,
    /** The combo uses cards from a set that is not released yet. */
    val isSpoiler: Boolean = false,
    /** Page of the combo on the database website. */
    val url: String,
) {
    /** Number of cards the combo needs, counting copies and "any card of a kind" slots. */
    val requiredCardCount: Int get() = cards.sumOf { it.quantity } + templates.sumOf { it.quantity }
}

@Serializable
data class ComboCard(
    val name: String,
    val quantity: Int = 1,
    val mustBeCommander: Boolean = false,
    /** Where the card has to be when the combo starts. */
    val zones: List<ComboZone> = emptyList(),
    /** Extra conditions on the card in its zone, e.g. "attached to ...". */
    val stateNotes: List<String> = emptyList(),
    /** Scryfall Oracle ID, if the database tells it. */
    val oracleId: String? = null,
    val typeLine: String? = null,
    /** Picture of the card given by the database. */
    val imageUrl: String? = null,
)

@Serializable
data class ComboTemplate(
    val name: String,
    val quantity: Int = 1,
    val zones: List<ComboZone> = emptyList(),
    val stateNotes: List<String> = emptyList(),
)

@Serializable
enum class ComboZone {
    HAND,
    BATTLEFIELD,
    COMMAND_ZONE,
    EXILE,
    GRAVEYARD,
    LIBRARY,
}

/** What the searched deck lacks for a combo that is not complete. */
@Serializable
data class MissingPieces(
    /** Specific cards that are missing (with the number of missing copies). */
    val cards: List<MissingCard> = emptyList(),
    /**
     * Used when no specific card is missing: the deck lacks a card matching one of these kinds.
     * With more than one entry it is not known which one is missing.
     */
    val templates: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = cards.isEmpty() && templates.isEmpty()
}

@Serializable
data class MissingCard(val name: String, val quantity: Int)

/** One search result. */
data class ComboMatch(
    val category: ComboCategory,
    val combo: Combo,
    val missing: MissingPieces = MissingPieces(),
)

/** A search result stored on the device. */
data class SavedComboSearch(
    val providerName: String,
    /** Fingerprint of the deck composition that was searched. */
    val deckFingerprint: String,
    val fetchedAt: Instant,
    /** Results, most popular first. */
    val matches: List<ComboMatch>,
    /** `false` if only a part of the results could be loaded. */
    val isComplete: Boolean,
    /** How many results the database has for the deck, if it told. */
    val totalAvailable: Int?,
)
