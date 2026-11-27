package ru.nyxsed.combobreaker.core.model

import java.time.Instant

data class Deck(
    val id: Long,
    val name: String,
    val format: DeckFormat,
    /** Description provided by the source; replaced on re-import. */
    val description: String? = null,
    /** User's own notes; never touched by re-import. */
    val notes: String? = null,
    val source: DeckSource = DeckSource.Manual,
    /** The deck the user currently plays with. At most one deck is active. */
    val isActive: Boolean = false,
    /**
     * Card ids of the deck's face: empty (no suitable card), one, or two for a pair of
     * commanders. See [ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector].
     */
    val faceCardIds: List<Long> = emptyList(),
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** A deck with aggregated data for list screens. */
data class DeckSummary(
    val deck: Deck,
    /** Cards of the playing deck: main deck plus commanders. */
    val deckCardCount: Int,
    val sideboardCardCount: Int,
    val commanderNames: List<String>,
    /** The cards of [Deck.faceCardIds], in the same order, to show their pictures. */
    val faceCards: List<DeckFaceCard> = emptyList(),
    /** Colors of the commanders and main deck; `null` when the cards are known only by name. */
    val colorIdentity: Set<MtgColor>? = null,
)

/** A face card with the printing the deck lists. */
data class DeckFaceCard(
    val cardId: Long,
    val name: String,
    val printing: CardPrinting = CardPrinting.Unknown,
)

/**
 * Game format of a deck.
 * Stored in the database by [name]: never rename existing entries without a Room migration.
 */
enum class DeckFormat {
    STANDARD,
    PIONEER,
    MODERN,
    LEGACY,
    VINTAGE,
    PAUPER,
    COMMANDER,
    PAUPER_COMMANDER,
    DUEL_COMMANDER,
    OATHBREAKER,
    PREDH,
    BRAWL,
    STANDARD_BRAWL,
    HISTORIC,
    TIMELESS,
    ALCHEMY,
    EXPLORER,
    GLADIATOR,
    PREMODERN,
    OLD_SCHOOL,
    PENNY_DREADFUL,
    OTHER,
}
