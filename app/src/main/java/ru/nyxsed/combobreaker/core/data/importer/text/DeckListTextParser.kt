package ru.nyxsed.combobreaker.core.data.importer.text

import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard

/** Result of parsing a text deck list. */
data class ParsedDeckList(
    val name: String?,
    val cards: List<ImportedDeckCard>,
    val unrecognizedLines: List<String>,
)

/**
 * Parser of common plain-text deck list exports (MTG Arena, MTGO, Moxfield/Archidekt text export).
 *
 * Supported:
 * - card lines `4 Lightning Bolt`, `4x Lightning Bolt`, `1 Sol Ring (CMM) 400`, `1 Card (SET) 12 *F*`;
 * - section headers `Commander`, `Companion`, `Deck`/`Main`/`Mainboard`, `Sideboard`,
 *   `Tokens` (case-insensitive, optional `//` prefix and `:` suffix);
 * - sections the app does not keep (`Maybeboard`, `Considering`): their cards are left out;
 * - `SB: 2 Card` sideboard prefix (MTGO);
 * - MTGO layout without headers, where a blank line separates the main deck from the sideboard;
 * - Arena `About` / `Name <deck name>` block.
 *
 * Lines that match nothing are reported, never silently turned into cards.
 */
object DeckListTextParser {

    private val CARD_LINE = Regex("""^(\d{1,3})\s*[xX]?\s+(.+)$""")
    private val PRINTING_SUFFIX = Regex("""^(.+?)\s+\(([A-Za-z0-9]{2,6})\)(?:\s+([A-Za-z0-9★\-]+))?$""")
    private val TRAILING_MARKERS = Regex("""(\s+\*[A-Za-z]+\*)+$|\s+#.*$""")
    private val SIDEBOARD_PREFIX = Regex("""^SB:\s*""", RegexOption.IGNORE_CASE)

    private val HEADERS: Map<String, DeckBoard?> = buildMap {
        listOf("commander", "commanders").forEach { put(it, DeckBoard.COMMANDER) }
        listOf("companion", "companions").forEach { put(it, DeckBoard.COMPANION) }
        listOf("deck", "main", "mainboard", "main deck", "maindeck").forEach { put(it, DeckBoard.MAIN) }
        listOf("sideboard", "side", "side board").forEach { put(it, DeckBoard.SIDEBOARD) }
        listOf("tokens", "token").forEach { put(it, DeckBoard.TOKENS) }
        listOf("signature spells", "signature spell", "signaturespells").forEach { put(it, DeckBoard.SIGNATURE_SPELLS) }
        listOf("attractions", "attraction").forEach { put(it, DeckBoard.ATTRACTIONS) }
        listOf("contraptions", "contraption").forEach { put(it, DeckBoard.CONTRAPTIONS) }
        listOf("stickers", "sticker").forEach { put(it, DeckBoard.STICKERS) }
        listOf("planes", "plane").forEach { put(it, DeckBoard.PLANES) }
        listOf("schemes", "scheme").forEach { put(it, DeckBoard.SCHEMES) }
        put("about", null)
    }

    /** Headers of sections the app does not keep. */
    private val SKIPPED_HEADERS = setOf("maybeboard", "maybe", "considering")

    fun parse(text: String): ParsedDeckList {
        val lines = text.lines().map { it.trim() }
        val hasHeaders = lines.any {
            headerOf(it) != null || headerKey(it) in SKIPPED_HEADERS || it.equals("about", ignoreCase = true)
        }

        var board = DeckBoard.MAIN
        var inAbout = false
        var isSkipping = false
        var name: String? = null
        var seenCardInCurrentBlock = false
        var switchedToSideboardByBlankLine = false
        val cards = mutableListOf<ImportedDeckCard>()
        val unrecognized = mutableListOf<String>()

        for (line in lines) {
            if (line.isEmpty()) {
                // MTGO layout: main deck, blank line, sideboard.
                if (!hasHeaders && seenCardInCurrentBlock && !switchedToSideboardByBlankLine) {
                    board = DeckBoard.SIDEBOARD
                    switchedToSideboardByBlankLine = true
                }
                seenCardInCurrentBlock = false
                continue
            }
            val header = headerKey(line)
            if (header != null && header in SKIPPED_HEADERS) {
                isSkipping = true
                inAbout = false
                seenCardInCurrentBlock = false
                continue
            }
            if (header != null && header in HEADERS) {
                isSkipping = false
                inAbout = header == "about"
                HEADERS[header]?.let { board = it }
                seenCardInCurrentBlock = false
                continue
            }
            if (inAbout) {
                if (line.startsWith("Name ", ignoreCase = true)) name = line.substring(5).trim().ifEmpty { null }
                continue
            }
            if (line.startsWith("//") || line.startsWith("#")) continue
            // A card marked as of the sideboard is of the sideboard wherever it stands.
            if (isSkipping && !SIDEBOARD_PREFIX.containsMatchIn(line)) continue

            val sideboardPrefixed = SIDEBOARD_PREFIX.containsMatchIn(line)
            val card = parseCardLine(line.replace(SIDEBOARD_PREFIX, ""))
            if (card == null) {
                unrecognized += line
                continue
            }
            cards += card.copy(board = if (sideboardPrefixed) DeckBoard.SIDEBOARD else board)
            seenCardInCurrentBlock = true
        }
        return ParsedDeckList(name = name, cards = cards, unrecognizedLines = unrecognized)
    }

    private fun headerOf(line: String): DeckBoard? = headerKey(line)?.let { HEADERS[it] }

    /** Normalized header text: `// Sideboard:` -> `sideboard`; `null` if the line looks like a card. */
    private fun headerKey(line: String): String? {
        if (CARD_LINE.matches(line)) return null
        val key = line.removePrefix("//").trim().removeSuffix(":").trim().lowercase()
        // Moxfield/Archidekt exports may add counts: "Sideboard (15)".
        return key.replace(Regex("""\s*\(\d+\)$"""), "").takeIf { it.isNotEmpty() }
    }

    private fun parseCardLine(line: String): ImportedDeckCard? {
        val match = CARD_LINE.matchEntire(line) ?: return null
        val quantity = match.groupValues[1].toInt()
        if (quantity <= 0) return null
        val rest = match.groupValues[2].replace(TRAILING_MARKERS, "").trim()
        val printingMatch = PRINTING_SUFFIX.matchEntire(rest)
        val cardName = (printingMatch?.groupValues?.get(1) ?: rest).trim()
        if (cardName.isEmpty()) return null
        val printing = printingMatch?.let {
            CardPrinting(
                setCode = it.groupValues[2].uppercase(),
                collectorNumber = it.groupValues[3].ifEmpty { null },
            )
        } ?: CardPrinting.Unknown
        return ImportedDeckCard(cardName = cardName, quantity = quantity, board = DeckBoard.MAIN, printing = printing)
    }
}
