package ru.nyxsed.combobreaker.core.domain.wishlist

import ru.nyxsed.combobreaker.core.model.WishlistItem

data class ParsedWishlist(
    val items: List<WishlistItem>,
    val unrecognizedLines: List<String>,
)

/**
 * The wish list as text, one card per line, the way Moxfield writes it:
 * `1 Agadeem's Awakening / Agadeem, the Undercrypt (ZNR) 90`. The printing and foil markers are
 * optional and are kept as written. Moxfield separates the faces of a card with ` / `, the app
 * (like Scryfall) with ` // `.
 */
object WishlistText {

    private val CARD_LINE = Regex("""^(\d{1,3})\s*[xX]?\s+(.+)$""")
    private val NAME_AND_PRINTING = Regex(
        """^(.+?)((?:\s+\([A-Za-z0-9]{2,6}\)(?:\s+[^\s*]+)?)?(?:\s+\*[A-Za-z]+\*)*)$""",
    )
    private val FACE_SEPARATOR = Regex("""\s+//?\s+""")

    fun format(items: List<WishlistItem>): String = items.joinToString("\n") { item ->
        listOfNotNull(item.quantity.toString(), item.name.replace(" // ", " / "), item.printing)
            .joinToString(" ")
    }

    /**
     * Blank lines are skipped. A card written on several lines becomes one item with the copies
     * added up and the printing of its first line: the list holds a card once.
     */
    fun parse(text: String): ParsedWishlist {
        val items = LinkedHashMap<String, WishlistItem>()
        val unrecognized = mutableListOf<String>()
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val item = parseLine(line)
            if (item == null) {
                unrecognized += line
            } else {
                val key = item.name.lowercase()
                val listed = items[key]
                items[key] = listed?.copy(quantity = listed.quantity + item.quantity) ?: item
            }
        }
        return ParsedWishlist(items.values.toList(), unrecognized)
    }

    private fun parseLine(line: String): WishlistItem? {
        val (count, rest) = CARD_LINE.matchEntire(line)?.destructured ?: return null
        val quantity = count.toInt().takeIf { it > 0 } ?: return null
        val (name, printing) = NAME_AND_PRINTING.matchEntire(rest)?.destructured ?: return null
        return WishlistItem(
            name = name.replace(FACE_SEPARATOR, " // "),
            quantity = quantity,
            printing = printing.trim().ifEmpty { null },
        )
    }
}
