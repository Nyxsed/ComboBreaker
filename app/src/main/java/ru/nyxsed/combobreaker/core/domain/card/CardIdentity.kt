package ru.nyxsed.combobreaker.core.domain.card

import ru.nyxsed.combobreaker.core.model.Card

/**
 * What is known about which Magic card a deck entry is, independent of the printing.
 * Printing identifiers (set, collector number, Scryfall card id) are deliberately not part of it:
 * different printings are the same card.
 */
data class CardIdentity(
    /** Scryfall Oracle ID. */
    val oracleId: String?,
    /**
     * Another printing-independent identifier given by an import source, with the source as a
     * prefix, e.g. `moxfield:YnN3B`. Identifiers of different sources cannot be compared.
     */
    val sourceKey: String?,
    /** [CardNames.matchKeys] of the name. */
    val nameKeys: Set<String>,
) {
    val sourceNamespace: String? get() = sourceKey?.substringBefore(':', missingDelimiterValue = "")

    /**
     * Whether two entries are the same card. The most reliable identifier both of them have
     * decides: Oracle ID, then an identifier of the same source, then the normalized name.
     */
    fun isSameCard(other: CardIdentity): Boolean = when {
        oracleId != null && other.oracleId != null -> oracleId.equals(other.oracleId, ignoreCase = true)
        sourceKey != null && other.sourceKey != null && sourceNamespace == other.sourceNamespace ->
            sourceKey == other.sourceKey
        else -> nameKeys.any { it in other.nameKeys }
    }

    companion object {
        fun of(card: Card) = CardIdentity(
            oracleId = card.oracleId?.ifBlank { null },
            sourceKey = card.sourceKey?.ifBlank { null },
            nameKeys = CardNames.matchKeys(card.name),
        )
    }
}
