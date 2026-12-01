package ru.nyxsed.combobreaker.core.model

/**
 * How a format treats a card, as Scryfall reports it (`legalities`).
 * Stored in the database by [name]: never rename existing entries without a Room migration.
 */
enum class Legality {
    LEGAL,

    /** Vintage: at most one copy. */
    RESTRICTED,
    BANNED,

    /** The card is not part of the format (e.g. too new or too old for it). */
    NOT_LEGAL,
    ;

    /** The card may be in a deck of the format (with the copy limit of [RESTRICTED] in mind). */
    val isPlayable: Boolean get() = this == LEGAL || this == RESTRICTED

    companion object {
        /** `null` for a status the app does not know. */
        fun fromScryfall(value: String?): Legality? = when (value) {
            "legal" -> LEGAL
            "restricted" -> RESTRICTED
            "banned" -> BANNED
            "not_legal" -> NOT_LEGAL
            else -> null
        }
    }
}

/** One official ruling of a card (Scryfall `rulings`). The date is `yyyy-MM-dd`, as Scryfall writes it. */
data class CardRuling(
    /** `wotc` or `scryfall`. */
    val source: String,
    val publishedAt: String,
    val comment: String,
)
