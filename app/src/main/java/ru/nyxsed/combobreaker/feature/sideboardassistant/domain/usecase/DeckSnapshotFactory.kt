package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase

import ru.nyxsed.combobreaker.core.data.importer.text.DeckListTextParser
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.OpponentCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import java.security.MessageDigest

/** Builds the snapshot of a deck, its fingerprint and the references of its cards. */
object DeckSnapshotFactory {

    private val SECTIONS: Map<DeckBoard, SnapshotSection> = mapOf(
        DeckBoard.COMMANDER to SnapshotSection.COMMANDER,
        DeckBoard.COMPANION to SnapshotSection.COMPANION,
        DeckBoard.SIGNATURE_SPELLS to SnapshotSection.SIGNATURE_SPELL,
        DeckBoard.MAIN to SnapshotSection.MAINBOARD,
        DeckBoard.SIDEBOARD to SnapshotSection.SIDEBOARD,
    )

    /**
     * References are numbered per section in the order of the names, so they depend only on the
     * composition: the same deck gives the same references, also after a restart of the app.
     * A card of two sections gets a reference in each.
     */
    fun create(deck: Deck, cards: List<DeckCard>): DeckSnapshot {
        val entries = composition(cards)
        val snapshotCards = SnapshotSection.entries.flatMap { section ->
            entries.filter { it.first == section }
                .sortedWith(compareBy({ it.second.card.name.lowercase() }, { it.second.card.id }))
                .mapIndexed { index, (_, deckCard) ->
                    val card = deckCard.card
                    SnapshotCard(
                        ref = "${section.refPrefix}_${(index + 1).toString().padStart(3, '0')}",
                        section = section,
                        cardId = card.id,
                        name = card.name,
                        quantity = deckCard.quantity,
                        oracleId = card.oracleId,
                        typeLine = card.typeLine,
                        manaCost = card.manaCost?.ifBlank { null },
                        manaValue = card.manaValue,
                        colors = card.colors.takeIf { it.isNotEmpty() }?.letters(),
                        oracleText = card.oracleText?.ifBlank { null },
                        colorIdentity = card.colorIdentity.takeIf { it.isNotEmpty() }?.letters(),
                        isProtected = deckCard.isProtected,
                        printing = deckCard.printing,
                    )
                }
        }
        return DeckSnapshot(deck.id, deck.name, deck.format, fingerprint(deck.format, cards), snapshotCards)
    }

    /**
     * Changes exactly when the format or the card, quantity or section of the deck changes; the
     * order of the list, notes, printings and card data do not matter. The card is identified by
     * its local id, which stays the same when an import adds data to it.
     */
    fun fingerprint(format: DeckFormat, cards: List<DeckCard>): String {
        val lines = composition(cards)
            .map { (section, deckCard) -> "${section.name}\t${deckCard.card.id}\t${deckCard.quantity}" }
            .sorted()
        val text = (listOf("format\t${format.name}") + lines).joinToString("\n")
        return MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .take(FINGERPRINT_BYTES)
            .joinToString("") { "%02x".format(it) }
    }

    /** Cards of the playing sections, one entry per card and section. */
    private fun composition(cards: List<DeckCard>): List<Pair<SnapshotSection, DeckCard>> =
        cards.filter { it.quantity > 0 }
            .mapNotNull { card -> SECTIONS[card.board]?.let { it to card } }
            .groupBy { (section, card) -> section to card.card.id }
            .map { (key, entries) ->
                key.first to entries.first().second.copy(quantity = entries.sumOf { it.second.quantity })
            }

    /** The request with the opponent's list, if given, read like an imported text list. */
    fun request(snapshot: DeckSnapshot, parameters: RequestParameters): SideboardRecommendationRequest {
        val parsed = parameters.opponentDecklist.takeIf { it.isNotBlank() }?.let(DeckListTextParser::parse)
        val opponent = parsed?.cards.orEmpty()
            .filter { it.board in SECTIONS }
            .mapIndexed { index, card ->
                OpponentCard(
                    ref = "OPP_${(index + 1).toString().padStart(3, '0')}",
                    name = card.cardName,
                    quantity = card.quantity,
                    isSideboard = card.board == DeckBoard.SIDEBOARD,
                )
            }
        return SideboardRecommendationRequest(snapshot, parameters, opponent, parsed?.unrecognizedLines.orEmpty())
    }

    private fun Set<MtgColor>.letters(): String =
        MtgColor.entries.filter { it in this }.joinToString("") { it.symbol.toString() }

    private const val FINGERPRINT_BYTES = 16
}
